package com.reebok.labelling.errorrecovery;

import com.amazonaws.auth.AWSCredentials;
import com.amazonaws.auth.AWSStaticCredentialsProvider;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.ScheduledEvent;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.PutObjectRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.reebok.labelling.constants.LabellingConstants;
import com.reebok.labelling.dto.CountrySizeDTO;
import com.reebok.labelling.dto.MaterialDTO;
import com.reebok.labelling.dto.VCodeDTO;
import com.reebok.labelling.enums.FieldCode;
import com.reebok.labelling.service.impl.CalculateLabelAttributesServiceImpl;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.Date;

public class ErrorRecoveryHandler implements RequestHandler<ScheduledEvent, String> {

    private static final Logger log = LoggerFactory.getLogger(ErrorRecoveryHandler.class);

    private String dbUrl;
    private String dbUsername;
    private String dbPassword;
    private String s3Bucket;
    private String s3Region;
    private String preparedPathPrefix;
    private String awsAccessKey;
    private String awsSecretKey;

    private AmazonS3 s3Client;
    private CalculateLabelAttributesServiceImpl calculateLabelAttributesService;

    public ErrorRecoveryHandler() {
        loadConfig();
        if (awsAccessKey != null && awsSecretKey != null) {
            AWSCredentials credentials = new BasicAWSCredentials(awsAccessKey, awsSecretKey);
            s3Client = AmazonS3ClientBuilder.standard()
                    .withCredentials(new AWSStaticCredentialsProvider(credentials))
                    .withRegion(s3Region)
                    .build();
            log.info("S3 Client initialized with explicit credentials");
        } else {
            s3Client = AmazonS3ClientBuilder.standard().withRegion(s3Region).build();
            log.info("S3 Client initialized with default credentials");
        }
        // Initialize the calculate label attributes service
        calculateLabelAttributesService = new CalculateLabelAttributesServiceImpl();
    }

    private void loadConfig() {
        Properties prop = new Properties();
        try (InputStream input = getClass().getClassLoader().getResourceAsStream("application.properties")) {
            if (input == null) {
                log.error("Unable to find application.properties");
                return;
            }
            prop.load(input);
            dbUrl = prop.getProperty("db.url");
            dbUsername = prop.getProperty("db.username");
            dbPassword = prop.getProperty("db.password");
            s3Bucket = prop.getProperty("s3.bucket");
            s3Region = prop.getProperty("s3.region");
            preparedPathPrefix = prop.getProperty("prepared.path.prefix");
            awsAccessKey = prop.getProperty("aws.accessKey");
            awsSecretKey = prop.getProperty("aws.secretKey");
        } catch (IOException ex) {
            log.error("Error loading configuration", ex);
        }
    }

    @Override
    public String handleRequest(ScheduledEvent event, Context context) {
        log.info("Starting Error Recovery Process...");
        Connection conn = null;
        try {
            conn = DriverManager.getConnection(dbUrl, dbUsername, dbPassword);
            conn.setAutoCommit(false);

            Map<Integer, Long> labelToErrorLogMap = fetchErrorLabelIds(conn);
            log.info("Found {} labels in ERROR state", labelToErrorLogMap.size());

            for (Map.Entry<Integer, Long> entry : labelToErrorLogMap.entrySet()) {
                Integer labelId = entry.getKey();
                Long errorLogId = entry.getValue();
                String orderNum = "UNKNOWN";
                try {
                    // Fetch order_num first for logging purposes
                    Map<String, Object> details = fetchLabelDetails(conn, labelId);
                    orderNum = (String) details.get("order_num");

                    int poItemId = processLabelRecovery(conn, labelId);
                    updatePoStatus(conn, poItemId);

                    // Mark as resolved in error_log by specific ID
                    resolveErrorLog(conn, errorLogId);

                    conn.commit();
                    log.info("Successfully recovered and committed label ID: {} for Order: {}", labelId, orderNum);
                } catch (Exception e) {
                    log.error("Failed to recover label ID: {}. Rolling back this transaction.", labelId, e);
                    try {
                        conn.rollback();
                        // Increment retry count for this specific error_log entry
                        logErrorToDb(conn, errorLogId, "Recovery failed for label " + labelId + ": " + e.getMessage());
                        conn.commit(); // Commit the error log entry
                    } catch (SQLException ex) {
                        log.error("Error during inner rollback/error logging", ex);
                    }
                }
            }

            log.info("Error Recovery Process Completed Successfully.");
            return "Success";
        } catch (Exception e) {
            log.error("Error in Error Recovery Lambda", e);
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException ex) {
                    log.error("Error during rollback", ex);
                }
            }
            return "Failure: " + e.getMessage();
        } finally {
            if (conn != null) {
                try {
                    conn.close();
                } catch (SQLException e) {
                    log.error("Error closing connection", e);
                }
            }
        }
    }

    private Map<Integer, Long> fetchErrorLabelIds(Connection conn) throws SQLException {
        Map<Integer, Long> labelToErrorLogMap = new HashMap<>();
        // Query to fetch labels that are in ERROR state and have unresolved errors
        // from either 'ADD LABEL' or 'PREPARE LABEL' modules
        // Now also fetching the error_log.id for precise updates
        String query = "SELECT el.id as error_log_id, ol.id as label_id, el.order_num, el.label_code " +
                "FROM error_log el " +
                "INNER JOIN order_label ol ON el.order_num = ol.order_num AND el.label_code = ol.label_code " +
                "WHERE el.module IN ('ADD LABEL', 'PREPARE LABEL') " +
                "AND el.retried_time < 3 " +
                "AND el.is_resolved = 0 " +
                "AND ol.order_label_status = 'ERROR'";
        try (PreparedStatement stmt = conn.prepareStatement(query);
                ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                int labelId = rs.getInt("label_id");
                long errorLogId = rs.getLong("error_log_id");
                labelToErrorLogMap.put(labelId, errorLogId);
                log.debug("Found label ID: {} with error_log ID: {}", labelId, errorLogId);
            }
        }
        return labelToErrorLogMap;
    }

    private int processLabelRecovery(Connection conn, int labelId) throws Exception {
        log.info("Recovering label ID: {}", labelId);

        // 1. Fetch Label Data
        Map<String, Object> labelRow = fetchLabelDetails(conn, labelId);
        int poItemId = getInt(labelRow, "po_item_id");

        String labelCode = (String) labelRow.get("label_code");
        String orderNum = (String) labelRow.get("order_num");

        // 2. Validate PO Item status (similar to addNewLabel logic)
        Map<String, Object> poItem = fetchPOItem(conn, poItemId);
        if (poItem.isEmpty()) {
            log.warn("PO Item not found for label ID: {}. Skipping recovery.", labelId);
            throw new Exception("PO Item not found");
        }

        String poStatus = (String) poItem.get("status");
        String poLevel = (String) poItem.get("level");

        // Check if PO status allows manual addition (level > 40 or status = LOCKED not
        // allowed)
        if (poLevel != null && Integer.parseInt(poLevel) > 40) {
            log.warn("PO level {} is greater than 40. Manual addition not allowed for label ID: {}. Skipping.", poLevel,
                    labelId);
            throw new Exception("PO Status: " + poStatus + " Manual Addition of Label not allowed");
        }

        if ("LOCKED".equalsIgnoreCase(poStatus)) {
            log.warn("PO is LOCKED. Manual addition not allowed for label ID: {}. Skipping.", labelId);
            throw new Exception("PO Status: LOCKED Manual Addition of Label not allowed");
        }

        // 3. Fetch Layout (validation of article/customer/factory will happen during
        // content generation)
        int labelIdInLayout = getInt(labelRow, "label_id");
        List<Map<String, Object>> layouts = fetchLabelLayout(conn, labelIdInLayout);
        if (layouts.isEmpty()) {
            log.warn("Label layout not found for label ID: {}. Skipping recovery.", labelId);
            throw new Exception("Label layout not found");
        }

        // 4. Generate Content (Proper Preparation)

        String labelContent = null;
        try {
            labelContent = generateLabelContent(conn, labelRow, layouts);
            if (labelContent == null || labelContent.isEmpty()) {
                log.warn("Generated label content is empty for label ID: {}. Skipping recovery.", labelId);
                throw new Exception("Generated label content is empty");
            }
        } catch (Exception e) {
            log.error("Error generating label content for label ID: {}. Skipping recovery.", labelId, e);
            throw new Exception("Error generating label content: " + e.getMessage());
        }

        // 6. Upload to S3 (only if content was successfully generated)
        int labelSequence = getInt(labelRow, "label_sequence");
        String fileName = orderNum + labelCode + labelSequence + ".txt";
        String datePath = new SimpleDateFormat("yyyyMMdd").format(new Date());
        String s3Key = preparedPathPrefix + "/" + datePath + "/" + orderNum + "/" + fileName;

        try {
            uploadToS3(s3Key, labelContent);
        } catch (Exception e) {
            log.error("Error uploading to S3 for label ID: {}. Skipping recovery.", labelId, e);
            throw new Exception("Error saving file to storage: " + e.getMessage());
        }

        // 7. Update Status
        updateLabelStatusToPrepared(conn, labelId, fileName, s3Key);

        // 8. Log Transaction
        logTransaction(conn, labelId, orderNum, labelCode, "ERROR", "PREPARED", "RECOVERY",
                "Reset from error state via recovery lambda");

        return poItemId;
    }

    private Map<String, Object> fetchLabelDetails(Connection conn, int labelId) throws SQLException {
        String query = "SELECT * FROM order_label WHERE id = ?";
        try (PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, labelId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rowToMap(rs);
                }
            }
        }
        throw new SQLException("Label not found: " + labelId);
    }

    private List<Map<String, Object>> fetchLabelLayout(Connection conn, int labelIdInLayout) throws SQLException {
        List<Map<String, Object>> layouts = new ArrayList<>();
        String query = "SELECT * FROM label_layout WHERE label_id = ? ORDER BY field_sequence ASC";
        try (PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, labelIdInLayout);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    layouts.add(rowToMap(rs));
                }
            }
        }
        return layouts;
    }

    private String generateLabelContent(Connection conn, Map<String, Object> labelRow,
            List<Map<String, Object>> layouts) throws Exception {
        StringBuilder content = new StringBuilder();

        List<Map<String, Object>> labelSizes = fetchLabelSizes(conn, getInt(labelRow, "id"));
        Map<String, Object> poItem = fetchPOItem(conn, getInt(labelRow, "po_item_id"));
        Map<String, Object> article = fetchArticle(conn, (String) labelRow.get("article_number"));
        Map<String, Object> customer = fetchCustomerByCode(conn, (String) poItem.get("customer_code"));
        Map<String, Object> factory = fetchFactory(conn, (String) poItem.get("factory_code"));
        Map<String, String> countryMap = fetchCountryMap(conn);
        Map<String, Object> label = fetchLabel(conn, getInt(labelRow, "label_id"));

        // Check if unisex sizing is required
        String labelCode = (String) label.get("label_code");
        boolean isUnisexSizingRequired = "Unisex".equals(article.get("gender"))
                && "Adult".equals(article.get("age_group"))
                && LabellingConstants.UNISEX_LABELS.contains(labelCode);

        // Fetch Model data if unisex sizing is required
        Map<String, Object> model = null;
        if (isUnisexSizingRequired) {
            String modelNum = (String) article.get("model_num");
            if (modelNum != null && !modelNum.isEmpty()) {
                model = fetchModel(conn, modelNum);
                if (model.isEmpty()) {
                    throw new Exception(
                            "Model " + modelNum + " is not present in the application. Unable to add the label.");
                }
            } else {
                throw new Exception("Model details are missing for article " + article.get("article_number")
                        + ". Unable to add the label.");
            }
        }

        // Prepare DTOs
        MaterialDTO materialDTO = null;
        VCodeDTO vcodeDTO = null;
        Map<String, String> vasMap = new HashMap<>();

        int lineCounter = 0;
        for (Map<String, Object> sizeRow : labelSizes) {
            int printQty = getInt(sizeRow, "label_print_quantity");
            if (printQty == 0)
                continue;

            // Build CountrySizeDTO for this size
            CountrySizeDTO countrySizeDTO = buildCountrySizeDTO(conn, sizeRow, article, labelCode);

            // Apply unisex sizing conversion if required
            if (isUnisexSizingRequired && model != null && countrySizeDTO != null) {
                String unisexFormula = (String) model.get("unisex_formula");
                applyUnisexSizing(countrySizeDTO, unisexFormula);
            }

            for (Map<String, Object> layout : layouts) {
                try {
                    // Convert field_code string to FieldCode enum
                    String fieldCodeStr = (String) layout.get("field_code");
                    FieldCode fieldCode = FieldCode.valueOf(fieldCodeStr);

                    // Get field properties from layout
                    int fieldLength = getInt(layout, "field_length");
                    String fieldType = (String) layout.get("field_type");
                    String fieldFormat = (String) layout.get("field_format");
                    String mandatory = (String) layout.get("mandatory");
                    String isLut = (String) layout.get("is_lut");
                    String labelIsLut = (String) label.get("is_lut");

                    // Call the service to calculate the attribute value
                    String labelOutput = calculateLabelAttributesService.calculateLabelAttribute(
                            fieldCode,
                            fieldLength,
                            fieldType,
                            fieldFormat != null ? fieldFormat : "",
                            mandatory != null ? mandatory : "N",
                            isLut != null ? isLut : "N",
                            labelIsLut != null ? labelIsLut : "N",
                            labelRow,
                            poItem,
                            sizeRow,
                            article,
                            customer,
                            factory,
                            countrySizeDTO,
                            materialDTO,
                            label,
                            countryMap,
                            vasMap,
                            vcodeDTO);

                    content.append(labelOutput);
                } catch (IllegalArgumentException e) {
                    // Field code not found in enum, log and use empty value
                    log.warn("Unknown field code: {}. Using empty value.", layout.get("field_code"));
                    String fieldType = (String) layout.get("field_type");
                    int fieldLength = getInt(layout, "field_length");
                    content.append(formatField("", fieldLength, fieldType));
                } catch (Exception e) {
                    log.error("Error calculating field {}: {}", layout.get("field_code"), e.getMessage());
                    throw e;
                }
            }

            if (lineCounter == 0) {
                Object orderQty = labelRow.get("order_quantity");
                content.append(orderQty != null ? orderQty.toString() : "");
            }
            content.append("\n");
            lineCounter++;
        }

        if (content.length() > 0 && content.charAt(content.length() - 1) == '\n') {
            content.setLength(content.length() - 1);
        }
        return content.toString();
    }

    private Map<String, Object> fetchLabel(Connection conn, int labelId) throws SQLException {
        // Join with label_usage table to get label_usage_code (matching Backend's
        // label.getLabelUsage().getLabelUsageCode())
        String query = "SELECT l.*, lu.label_usage_code FROM label l " +
                "LEFT JOIN label_usage lu ON l.label_usage_id = lu.id " +
                "WHERE l.id = ?";
        try (PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, labelId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next())
                    return rowToMap(rs);
            }
        }
        return new HashMap<>();
    }

    private Map<String, Object> fetchModel(Connection conn, String modelNum) throws SQLException {
        String query = "SELECT * FROM model WHERE model_num = ?";
        try (PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setString(1, modelNum);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next())
                    return rowToMap(rs);
            }
        }
        return new HashMap<>();
    }

    private CountrySizeDTO buildCountrySizeDTO(Connection conn, Map<String, Object> sizeRow,
            Map<String, Object> article, String labelCode) throws SQLException {
        // Get technical size and customer size
        String technicalIndex = (String) sizeRow.get("technical_index");
        String customerSize = (String) sizeRow.get("customer_size");
        String division = (String) article.get("division_code");
        String ageGroup = (String) article.get("age_group");
        String gender = (String) article.get("gender");

        // Get gender_age_group mapping
        String genderAgeGroup = "";
        String gagQuery = "SELECT gender_agegroup FROM gender_agegroup_map WHERE age_group = ? AND gender = ?";
        try (PreparedStatement stmt = conn.prepareStatement(gagQuery)) {
            stmt.setString(1, ageGroup);
            stmt.setString(2, gender);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next())
                    genderAgeGroup = rs.getString(1);
            }
        }

        // Get label country lookup for this label
        Map<String, String> labelCountryLookup = fetchLabelCountryLookup(conn, labelCode);

        // Fetch size data from country_size_lookup
        String sizeQuery = "SELECT * FROM country_size_lookup WHERE division = ? AND gender_age_group = ? AND usa_size = ?";
        try (PreparedStatement stmt = conn.prepareStatement(sizeQuery)) {
            stmt.setString(1, division);
            stmt.setString(2, genderAgeGroup);
            stmt.setString(3, customerSize);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    CountrySizeDTO dto = CountrySizeDTO.builder()
                            .technicalSize(Integer.parseInt(technicalIndex))
                            .size1(getSizeForCountry(rs, labelCountryLookup.get("size1_country"), division))
                            .size1country(labelCountryLookup.get("size1_country"))
                            .size2(getSizeForCountry(rs, labelCountryLookup.get("size2_country"), division))
                            .size2country(labelCountryLookup.get("size2_country"))
                            .size3(getSizeForCountry(rs, labelCountryLookup.get("size3_country"), division))
                            .size3country(labelCountryLookup.get("size3_country"))
                            .size4(getSizeForCountry(rs, labelCountryLookup.get("size4_country"), division))
                            .size4country(labelCountryLookup.get("size4_country"))
                            .size5(getSizeForCountry(rs, labelCountryLookup.get("size5_country"), division))
                            .size5country(labelCountryLookup.get("size5_country"))
                            .size6(getSizeForCountry(rs, labelCountryLookup.get("size6_country"), division))
                            .size6country(labelCountryLookup.get("size6_country"))
                            .size7(getSizeForCountry(rs, labelCountryLookup.get("size7_country"), division))
                            .size7country(labelCountryLookup.get("size7_country"))
                            .size8(getSizeForCountry(rs, labelCountryLookup.get("size8_country"), division))
                            .size8country(labelCountryLookup.get("size8_country"))
                            .sizecm(rs.getString("cm_size"))
                            .sizecmcountry("CM")
                            .sizemm(rs.getString("mm_size"))
                            .sizemmcountry("MM")
                            .sizeUsa(rs.getString("usa_size"))
                            .sizeEurope(rs.getString("europe_size"))
                            .sizeUk(rs.getString("uk_size"))
                            .sizeBr(rs.getString("brazil_size"))
                            .sizeArgentina(rs.getString("argentina_size"))
                            .sizeRussia(rs.getString("russia_size"))
                            .sizeCl(rs.getString("chile_size"))
                            .build();
                    return dto;
                }
            }
        }
        return null;
    }

    private String getSizeForCountry(ResultSet rs, String country, String division) throws SQLException {
        if (country == null || country.isEmpty())
            return "";

        if (LabellingConstants.APPAREL.equalsIgnoreCase(division)) {
            switch (country.toUpperCase()) {
                case "USA":
                case "US":
                    return rs.getString("usa_size");
                case "UK":
                case "GB":
                    return rs.getString("britain_size");
                case "EUR":
                    return rs.getString("europe_size");
                case "DE":
                case "GE":
                    return rs.getString("german_size");
                case "FR":
                    return rs.getString("french_size");
                case "IT":
                    return rs.getString("italy_size");
                case "ES":
                    return rs.getString("spain_size");
                case "CA":
                    return rs.getString("canada_size");
                case "JP":
                    return rs.getString("japan_size");
                case "BR":
                    return rs.getString("brazil_size");
                case "CM":
                    return rs.getString("cm_size");
                case "MM":
                    return rs.getString("mm_size");
                case "CL":
                    return rs.getString("chile_size");
                default:
                    return "";
            }
        } else {
            switch (country.toUpperCase()) {
                case "USA":
                case "US":
                    return rs.getString("usa_size");
                case "GB":
                    return rs.getString("britain_size");
                case "FR":
                    return rs.getString("french_size");
                case "DE":
                case "GE":
                    return rs.getString("german_size");
                case "IT":
                    return rs.getString("italy_size");
                case "ES":
                    return rs.getString("spain_size");
                case "CA":
                    return rs.getString("canada_size");
                case "JP":
                    return rs.getString("japan_size");
                case "AR":
                    return rs.getString("argentina_size");
                case "BR":
                    return rs.getString("brazil_size");
                case "MX":
                    return rs.getString("mexico_size");
                case "UK":
                    return rs.getString("uk_size");
                case "EUR":
                    return rs.getString("europe_size");
                case "CL":
                    return rs.getString("chile_size");
                case "CN":
                    return rs.getString("china_size");
                case "RU":
                    return rs.getString("russia_size");
                case "TW":
                    return rs.getString("taiwan_size");
                case "CM":
                    return rs.getString("cm_size");
                case "MM":
                    return rs.getString("mm_size");
                default:
                    return "";
            }
        }
    }

    private void applyUnisexSizing(CountrySizeDTO countrySizeDTO, String unisexFormula) {
        if (unisexFormula == null || unisexFormula.isEmpty())
            return;

        // Convert USA sizes using the unisex formula
        if ("USA".equals(countrySizeDTO.getSize1country()) || "US".equals(countrySizeDTO.getSize1country())) {
            countrySizeDTO.setSize1(convertSize(countrySizeDTO.getSize1(), unisexFormula));
        }
        if ("USA".equals(countrySizeDTO.getSize2country()) || "US".equals(countrySizeDTO.getSize2country())) {
            countrySizeDTO.setSize2(convertSize(countrySizeDTO.getSize2(), unisexFormula));
        }
        if ("USA".equals(countrySizeDTO.getSize3country()) || "US".equals(countrySizeDTO.getSize3country())) {
            countrySizeDTO.setSize3(convertSize(countrySizeDTO.getSize3(), unisexFormula));
        }
        if ("USA".equals(countrySizeDTO.getSize4country()) || "US".equals(countrySizeDTO.getSize4country())) {
            countrySizeDTO.setSize4(convertSize(countrySizeDTO.getSize4(), unisexFormula));
        }
        if ("USA".equals(countrySizeDTO.getSize5country()) || "US".equals(countrySizeDTO.getSize5country())) {
            countrySizeDTO.setSize5(convertSize(countrySizeDTO.getSize5(), unisexFormula));
        }
        if ("USA".equals(countrySizeDTO.getSize6country()) || "US".equals(countrySizeDTO.getSize6country())) {
            countrySizeDTO.setSize6(convertSize(countrySizeDTO.getSize6(), unisexFormula));
        }
        if ("USA".equals(countrySizeDTO.getSize7country()) || "US".equals(countrySizeDTO.getSize7country())) {
            countrySizeDTO.setSize7(convertSize(countrySizeDTO.getSize7(), unisexFormula));
        }
        if ("USA".equals(countrySizeDTO.getSize8country()) || "US".equals(countrySizeDTO.getSize8country())) {
            countrySizeDTO.setSize8(convertSize(countrySizeDTO.getSize8(), unisexFormula));
        }
        if (countrySizeDTO.getSizeUsa() != null) {
            countrySizeDTO.setSizeUsa(convertSize(countrySizeDTO.getSizeUsa(), unisexFormula));
        }
    }

    private String convertSize(String size, String unisexFormula) {
        if (size == null || size.isEmpty())
            return size;
        try {
            String usaSize = LabellingConstants.UNISEX_SIZE; // "M size / W "
            usaSize = usaSize.replace("size", size);
            float sizeValue = Float.parseFloat(size) + Float.parseFloat(unisexFormula);
            usaSize = usaSize + sizeValue;
            if (usaSize.endsWith(".0")) {
                usaSize = usaSize.substring(0, usaSize.length() - 2);
            }
            return usaSize;
        } catch (NumberFormatException e) {
            return size;
        }
    }

    private Map<String, String> fetchCountryMap(Connection conn) throws SQLException {
        Map<String, String> map = new HashMap<>();
        // Fetch all country fields to match Backend's Country entity access patterns
        String query = "SELECT iso_code, country_name, country_code_num, bar_code_type FROM country";
        try (PreparedStatement stmt = conn.prepareStatement(query);
                ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                String isoCode = rs.getString("iso_code");
                String countryName = rs.getString("country_name");
                String countryCodeNum = rs.getString("country_code_num");
                String barcodeType = rs.getString("bar_code_type");

                // Populate map with multiple entries per country to support different access
                // patterns
                // Pattern 1: iso_code -> country_name (for MADE_IN_COUNTRY_TEXT,
                // SHIP_COUNTRY_NAME, etc.)
                if (countryName != null) {
                    map.put(isoCode, countryName);
                }

                // Pattern 2: iso_code + "_num" -> country_code_num (for COUNTRY_OF_ORIGIN_NUM)
                if (countryCodeNum != null) {
                    map.put(isoCode + "_num", countryCodeNum);
                }

                // Pattern 3: iso_code + "_iso" -> iso_code (for ISO_COUNTRY_CODE)
                if (isoCode != null) {
                    map.put(isoCode + "_iso", isoCode);
                }

                // Pattern 4: iso_code -> barcode_type (for BARCODE type comparison with UPC)
                // Note: This overwrites Pattern 1, so we need to handle this differently
                // The Backend checks countryMap.get(ship_to_country).getBarCodeType()
                // We'll store barcode_type with a different suffix
                if (barcodeType != null) {
                    map.put(isoCode + "_barcode", barcodeType);
                }
            }
        }
        return map;
    }

    private Map<String, String> fetchLabelCountryLookup(Connection conn, String labelCode) throws SQLException {
        Map<String, String> map = new HashMap<>();
        String query = "SELECT * FROM label_country_lookup WHERE label_code = ?";
        try (PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setString(1, labelCode);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    ResultSetMetaData meta = rs.getMetaData();
                    for (int i = 1; i <= meta.getColumnCount(); i++) {
                        map.put(meta.getColumnLabel(i).toLowerCase(), rs.getString(i));
                    }
                }
            }
        }
        return map;
    }

    private String formatField(Object value, int length, String type) {
        String s = (value == null) ? "" : value.toString();
        // If it's numeric and length > 0, we might need leading zeros (simplified for
        // now)
        if (s.length() > length) {
            return s.substring(0, length);
        }
        return String.format("%-" + length + "s", s);
    }

    private void uploadToS3(String key, String content) throws Exception {
        try {
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentType("text/plain");
            metadata.setContentLength(bytes.length);

            s3Client.putObject(new PutObjectRequest(s3Bucket, key, new ByteArrayInputStream(bytes), metadata));
            log.info("Uploaded label file to s3://{}/{}", s3Bucket, key);
        } catch (Exception e) {
            log.error("Failed to upload file to S3. Bucket: {}, Key: {}, Error: {}", s3Bucket, key, e.getMessage(), e);
            throw new Exception("S3 upload failed for key: " + key + ". Error: " + e.getMessage(), e);
        }
    }

    private void updateLabelStatusToPrepared(Connection conn, int labelId, String fileName, String filePath)
            throws SQLException {
        String update = "UPDATE order_label SET order_label_status = 'PREPARED', order_label_level = '20', " +
                "label_file_name = ?, order_label_file_path = ?, error_date = NULL, error_file_name = NULL " +
                "WHERE id = ?";
        try (PreparedStatement stmt = conn.prepareStatement(update)) {
            stmt.setString(1, fileName);
            stmt.setString(2, filePath);
            stmt.setInt(3, labelId);
            stmt.executeUpdate();
        }
    }

    private void logTransaction(Connection conn, int labelId, String orderNum, String labelCode, String oldStatus,
            String newStatus, String action, String description) throws SQLException {
        String insert = "INSERT INTO transaction_status_log (po_number, label_id, action, old_status, new_status, action_description, label_code, created_by, created_date) "
                +
                "VALUES (?, ?, ?, ?, ?, ?, ?, 'RECOVERY_LAMBDA', NOW())";
        try (PreparedStatement stmt = conn.prepareStatement(insert)) {
            stmt.setString(1, orderNum);
            stmt.setString(2, String.valueOf(labelId));
            stmt.setString(3, action);
            stmt.setString(4, oldStatus);
            stmt.setString(5, newStatus);
            stmt.setString(6, description);
            stmt.setString(7, labelCode);
            stmt.executeUpdate();
        }
    }

    private void resolveErrorLog(Connection conn, Long errorLogId) throws SQLException {
        if (errorLogId == null)
            return;
        String update = "UPDATE error_log SET is_resolved = 1 WHERE id = ?";
        try (PreparedStatement stmt = conn.prepareStatement(update)) {
            stmt.setLong(1, errorLogId);
            int rows = stmt.executeUpdate();
            if (rows > 0) {
                log.info("Marked error_log ID {} as resolved", errorLogId);
            }
        }
    }

    private void logErrorToDb(Connection conn, Long errorLogId, String description) throws SQLException {
        if (errorLogId == null) {
            log.warn("Cannot increment retry count: error_log ID is null");
            return;
        }

        // Update retried_time for this specific error_log entry
        String updateQuery = "UPDATE error_log SET retried_time = retried_time + 1 WHERE id = ? AND is_resolved = 0";
        try (PreparedStatement stmt = conn.prepareStatement(updateQuery)) {
            stmt.setLong(1, errorLogId);
            int rowsUpdated = stmt.executeUpdate();

            if (rowsUpdated > 0) {
                log.info("Incremented retry count for error_log ID: {}", errorLogId);
            } else {
                log.warn("No unresolved error_log entry found for ID: {}", errorLogId);
            }
        }
    }

    private void updatePoStatus(Connection conn, int poItemId) throws SQLException {
        // Simplified PO Status sync: if all labels are PREPARED, set PO to PREPARED
        String check = "SELECT count(*) as total, sum(CASE WHEN order_label_status = 'PREPARED' THEN 1 ELSE 0 END) as prepared_count "
                +
                "FROM order_label WHERE po_item_id = ?";
        try (PreparedStatement stmt = conn.prepareStatement(check)) {
            stmt.setInt(1, poItemId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    int total = rs.getInt("total");
                    int prepared = rs.getInt("prepared_count");
                    if (total > 0 && total == prepared) {
                        String update = "UPDATE po_item SET status = 'PREPARED', level = '20' WHERE id = ?";
                        try (PreparedStatement uStmt = conn.prepareStatement(update)) {
                            uStmt.setInt(1, poItemId);
                            uStmt.executeUpdate();
                        }
                    }
                }
            }
        }
    }

    // Helper methods for fetching related data
    private List<Map<String, Object>> fetchLabelSizes(Connection conn, int orderLabelId) throws SQLException {
        List<Map<String, Object>> list = new ArrayList<>();
        String query = "SELECT * FROM order_label_size WHERE order_label_id = ?";
        try (PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, orderLabelId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    list.add(rowToMap(rs));
                }
            }
        }
        return list;
    }

    private Map<String, Object> fetchPOItem(Connection conn, int poItemId) throws SQLException {
        String query = "SELECT * FROM po_item WHERE id = ?";
        try (PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, poItemId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next())
                    return rowToMap(rs);
            }
        }
        return new HashMap<>();
    }

    private Map<String, Object> fetchArticle(Connection conn, String articleNum) throws SQLException {
        String query = "SELECT * FROM article WHERE article_number = ?";
        try (PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setString(1, articleNum);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next())
                    return rowToMap(rs);
            }
        }
        return new HashMap<>();
    }

    private Map<String, Object> fetchCustomerByCode(Connection conn, String customerCode) throws SQLException {
        String query = "SELECT * FROM customer WHERE customer_code = ?";
        try (PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setString(1, customerCode);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next())
                    return rowToMap(rs);
            }
        }
        return new HashMap<>();
    }

    private Map<String, Object> fetchFactory(Connection conn, String factoryCode) throws SQLException {
        String query = "SELECT * FROM factory WHERE factory_code = ?";
        try (PreparedStatement stmt = conn.prepareStatement(query)) {
            stmt.setString(1, factoryCode);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next())
                    return rowToMap(rs);
            }
        }
        return new HashMap<>();
    }

    private Map<String, Object> rowToMap(ResultSet rs) throws SQLException {
        Map<String, Object> map = new HashMap<>();
        ResultSetMetaData meta = rs.getMetaData();
        int cols = meta.getColumnCount();
        for (int i = 1; i <= cols; i++) {
            map.put(meta.getColumnLabel(i).toLowerCase(), rs.getObject(i));
        }
        return map;
    }

    private int getInt(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val instanceof Number) {
            return ((Number) val).intValue();
        }
        if (val instanceof String) {
            try {
                return Integer.parseInt((String) val);
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }

    // Main method for local testing
    public static void main(String[] args) {
        ErrorRecoveryHandler handler = new ErrorRecoveryHandler();
        handler.handleRequest(null, null);
    }
}
