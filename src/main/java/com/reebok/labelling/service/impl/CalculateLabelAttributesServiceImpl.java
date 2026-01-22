package com.reebok.labelling.service.impl;

import java.util.Date;
import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import com.reebok.labelling.constants.LabellingConstants;
import com.reebok.labelling.dto.CountrySizeDTO;
import com.reebok.labelling.dto.MaterialDTO;
import com.reebok.labelling.dto.VCodeDTO;
import com.reebok.labelling.enums.DateFormats;
import com.reebok.labelling.enums.FieldCode;
import com.reebok.labelling.exception.InvalidFieldLengthException;
import com.reebok.labelling.exception.InvalidFieldTypeException;
import com.reebok.labelling.exception.MandatoryFieldMissingException;
import com.reebok.labelling.utility.DateUtil;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class CalculateLabelAttributesServiceImpl {

    /**
     * Calculate label attribute value based on field code
     * Adapted to work with Map-based data structures instead of JPA entities
     * 
     * @param fieldCode      - the field code enum value
     * @param fieldLength    - expected field length
     * @param fieldType      - field type (DT, N, AN, A)
     * @param fieldFormat    - format for date fields
     * @param mandatory      - whether field is mandatory (Y/N)
     * @param isLut          - whether field is LUT
     * @param labelIsLut     - whether label is LUT
     * @param orderLabel     - order label data as Map
     * @param poItem         - PO item data as Map
     * @param orderLabelSize - order label size data as Map
     * @param article        - article data as Map
     * @param customer       - customer data as Map
     * @param factory        - factory data as Map
     * @param countrySize    - country size DTO
     * @param materialDTO    - material DTO
     * @param label          - label data as Map
     * @param countryMap     - country code to country name mapping
     * @param vasMap         - VAS data mapping
     * @param vcodeDTO       - V-code DTO
     * @return calculated field value as String
     * @throws InvalidFieldTypeException
     * @throws InvalidFieldLengthException
     * @throws MandatoryFieldMissingException
     */
    public String calculateLabelAttribute(
            FieldCode fieldCode,
            int fieldLength,
            String fieldType,
            String fieldFormat,
            String mandatory,
            String isLut,
            String labelIsLut,
            Map<String, Object> orderLabel,
            Map<String, Object> poItem,
            Map<String, Object> orderLabelSize,
            Map<String, Object> article,
            Map<String, Object> customer,
            Map<String, Object> factory,
            CountrySizeDTO countrySize,
            MaterialDTO materialDTO,
            Map<String, Object> label,
            Map<String, String> countryMap,
            Map<String, String> vasMap,
            VCodeDTO vcodeDTO)
            throws InvalidFieldTypeException, InvalidFieldLengthException, MandatoryFieldMissingException {

        log.debug("fieldcode name:{}", fieldCode);

        Object value = null;

        switch (fieldCode) {
            case LABEL:
                value = orderLabel.get("label_code");
                break;
            case FACTORY_LINE:
                value = poItem.get("factory_code");
                break;
            case PREP_DATE:
            case PREP_DATE_YYYYMMDD:
                value = orderLabel.get("preparation_date");
                break;
            case ARTICLE_NUMBER:
                value = article.get("article_number");
                break;
            case ORDER_LABEL_ID:
                value = orderLabel.get("id");
                break;
            case TECHNICAL_INDEX:
            case TECHNICAL_SIZE:
                value = orderLabelSize.get("technical_index");
                break;
            case CUSTOMER_ORDER_NUM:
                value = poItem.get("customer_order_num");
                break;
            case EAN:
                value = orderLabelSize.get("ean_bar_code");
                break;
            case SIZE_1:
                value = countrySize != null ? countrySize.getSize1() : null;
                break;
            case SIZE_1_COUNTRY:
                value = countrySize != null ? countrySize.getSize1country() : null;
                break;
            case SIZE_2:
                value = countrySize != null ? countrySize.getSize2() : null;
                break;
            case SIZE_2_COUNTRY:
                value = countrySize != null ? countrySize.getSize2country() : null;
                break;
            case SIZE_3:
                value = countrySize != null ? countrySize.getSize3() : null;
                break;
            case SIZE_3_COUNTRY:
                value = countrySize != null ? countrySize.getSize3country() : null;
                break;
            case SIZE_4:
                value = countrySize != null ? countrySize.getSize4() : null;
                break;
            case SIZE_4_COUNTRY:
                value = countrySize != null ? countrySize.getSize4country() : null;
                break;
            case SIZE_5:
                value = countrySize != null ? countrySize.getSize5() : null;
                break;
            case SIZE_5_COUNTRY:
                value = countrySize != null ? countrySize.getSize5country() : null;
                break;
            case SIZE_5_FOR_CM_SIZE:
                value = countrySize != null ? countrySize.getSizecm() : null;
                break;
            case SIZE_6_FOR_MM_SIZE:
                value = countrySize != null ? countrySize.getSizemmcountry() : null;
                break;
            case SIZE_CM:
                value = countrySize != null ? countrySize.getSizecm() : null;
                break;
            case SIZE_MM:
                value = countrySize != null ? countrySize.getSizemm() : null;
                break;
            case SIZE_MM_COUNTRY:
                value = "MM";
                break;
            case LABEL_TYPE:
                value = label.get("label_usage_code");
                break;
            case PO_NO:
                value = poItem.get("order_number");
                break;
            case ARTICLE_NO:
                value = article.get("article_number");
                break;
            case QUANTITY_TO_PRINT:
                value = orderLabelSize.get("label_print_quantity");
                break;
            case PREP_TIME:
            case PREP_TIME_HHMMSS:
                value = orderLabel.get("preparation_date");
                break;
            case LIAISON_OFFICE:
                return LabellingConstants.LIAISON_OFFICE;
            case COUNTRY_OF_ORIGIN_NUM:
                String coo = (String) poItem.get("country_of_origin");
                value = countryMap.get(coo + "_num");
                break;
            case SEQUENCE_NO:
                value = orderLabel.get("label_sequence");
                break;
            case LAST_CONF_SUP_DATE:
                value = poItem.get("last_production_date");
                break;
            case CUSTOMER_NO:
                if (LabellingConstants.ONE_TIME_CUSTOMER.equalsIgnoreCase((String) customer.get("customer_code"))) {
                    value = StringUtils.isNotEmpty((String) poItem.get("ship_to_customer"))
                            ? poItem.get("ship_to_customer")
                            : poItem.get("sold_to_customer");
                } else {
                    value = customer.get("customer_code");
                }
                break;
            case ARTICLE_BARCODE_TYPE:
                boolean isUpcCode = false;
                if (StringUtils.equals(countryMap.get(poItem.get("ship_to_country") + "_barcode"),
                        LabellingConstants.UPC)) {
                    isUpcCode = true;
                }
                value = StringUtils.isNotEmpty((String) customer.get("article_barcode_type"))
                        ? customer.get("article_barcode_type")
                        : isUpcCode ? LabellingConstants.UPC : LabellingConstants.EAN;
                break;
            case ISO_COUNTRY_CODE:
                value = countryMap.get(poItem.get("country_of_origin") + "_iso");
                break;
            case PRODUCT_GROUP_NAME_E:
                value = article.get("product_group_description");
                break;
            case PRODUCT_NAME_RBK:
                value = article.get("model_description");
                break;
            case SIZE_7:
                value = countrySize != null ? countrySize.getSize7() : null;
                break;
            case SIZE_7_COUNTRY:
                value = countrySize != null ? countrySize.getSize7country() : null;
                break;
            case SIZE_8:
                value = countrySize != null ? countrySize.getSize8() : null;
                break;
            case SIZE_8_COUNTRY:
                value = countrySize != null ? countrySize.getSize8country() : null;
                break;
            case WORKING_NUMBER:
                value = article.get("working_number");
                break;
            case BOX_LABEL_CATEGORY_EN:
            case BOX_LABEL_CATEGORY_FR:
            case BOX_LABEL_CATEGORY_SP:
                value = article.get("sports_category_description");
                break;
            case COLOR_DESCRIPTION_SHORT_E:
            case COLOR_DESCRIPTION_SHORT_FR:
                value = article.get("plm_color");
                break;
            case GENDER_TEXT:
            case GENDER_TEXT_FR:
            case GENDER_TEXT_SP:
                value = article.get("gender_age_main");
                break;
            case GREEN_POINT:
                value = StringUtils.isEmpty((String) customer.get("green_point")) ? "N" : "Y";
                break;
            case MADE_IN_COUNTRY_TEXT:
            case MADE_IN_CTRY_TXT_FR:
                String originCountry = (String) poItem.get("country_of_origin");
                value = countryMap.get(originCountry) != null ? countryMap.get(originCountry).toUpperCase() : "";
                break;
            case MADE_IN_TEXT:
            case MADE_IN_TEXT_FR:
            case MADE_IN_TEXT_SP:
                value = "MADE IN";
                break;
            case PICTOGRAM_1:
                value = materialDTO != null ? materialDTO.getPictogram1() : null;
                break;
            case PICTOGRAM_2:
                value = materialDTO != null ? materialDTO.getPictogram2() : null;
                break;
            case PICTOGRAM_3:
                value = materialDTO != null ? materialDTO.getPictogram3() : null;
                break;
            case PICTOGRAM_4:
                value = materialDTO != null ? materialDTO.getPictogram4() : null;
                break;
            case PICTOGRAM_5:
                value = materialDTO != null ? materialDTO.getPictogram5() : null;
                break;
            case PICTOGRAM_6:
                value = materialDTO != null ? materialDTO.getPictogram6() : null;
                break;
            case PICTOGRAM_7:
                value = materialDTO != null ? materialDTO.getPictogram7() : null;
                break;
            case PICTOGRAM_8:
                value = materialDTO != null ? materialDTO.getPictogram8() : null;
                break;
            case PICTOGRAM_9:
                value = materialDTO != null ? materialDTO.getPictogram9() : null;
                break;
            case BOX_LABEL_CATEGORY_ENG_FRE:
                value = article.get("sports_category_description");
                break;
            case MATERIAL_1:
                value = materialDTO != null ? materialDTO.getMaterial1() : null;
                break;
            case MATERIAL_2:
                value = materialDTO != null ? materialDTO.getMaterial2() : null;
                break;
            case MATERIAL_3:
                value = materialDTO != null ? materialDTO.getMaterial3() : null;
                break;
            case MATERIAL_4:
                value = materialDTO != null ? materialDTO.getMaterial4() : null;
                break;
            case MATERIAL_5:
                value = materialDTO != null ? materialDTO.getMaterial5() : null;
                break;
            case MATERIAL_6:
                value = materialDTO != null ? materialDTO.getMaterial6() : null;
                break;
            case MATERIAL_7:
                value = materialDTO != null ? materialDTO.getMaterial7() : null;
                break;
            case MATERIAL_8:
                value = materialDTO != null ? materialDTO.getMaterial8() : null;
                break;
            case MATERIAL_9:
                value = materialDTO != null ? materialDTO.getMaterial9() : null;
                break;
            case VERSION:
                value = StringUtils.join("0", label.get("version"));
                break;
            case BARCODE:
                if (StringUtils.equals(countryMap.get(poItem.get("ship_to_country") + "_barcode"),
                        LabellingConstants.UPC)) {
                    value = orderLabelSize.get("upc_bar_code");
                } else {
                    value = orderLabelSize.get("ean_bar_code");
                }
                break;
            case COLOR_DESC:
                value = article.get("plm_color");
                break;
            case PRODUCT_GRUOP_NAME_F:
                value = article.get("product_group_description");
                break;
            case SIZE_6:
                value = countrySize != null ? countrySize.getSize6() : null;
                break;
            case SIZE_6_COUNTRY:
                value = countrySize != null ? countrySize.getSize6country() : null;
                break;
            case PRODUCT_TYPE_NAME_RU:
                value = article.get("product_type_description");
                break;
            case SIZE_RU:
                value = countrySize != null ? countrySize.getSizeRussia() : null;
                break;
            case SIZE_RU_COUNTRY:
                value = "RU";
                break;
            case QUANTITY_PER_CARTON:
            case RBK_CARTON_BARCODE_EANUCC128:
            case SHIP_ADDRESS_4:
            case SHIP_ADDRESS_5:
                value = "";
                break;
            case SHIP_ADDRESS_1: // Shipping Address from po_item.If not available fetch from customer
                value = poItem.get("shipping_address_line_1");
                break;
            case SHIP_ADDRESS_2:
                value = poItem.get("shipping_address_line_2");
                break;
            case SHIP_ADDRESS_3:
                value = poItem.get("shipping_address_line_3");
                break;
            case SHIP_COUNTRY_NAME:
                value = countryMap.get(poItem.get("ship_to_country"));
                break;
            case CUSTOMER_SIZE:
                value = orderLabelSize.get("customer_size");
                break;
            case SIZE_AR:
                value = countrySize != null ? countrySize.getSizeArgentina() : null;
                break;
            case SIZE_USA:
                value = countrySize != null ? countrySize.getSizeUsa() : null;
                break;
            case SIZE_USA_COUNTRY:
                value = "USA";
                break;
            case SIZE_CM_COUNTRY:
                value = "CM";
                break;
            case SIZE_EUR:
                value = countrySize != null ? countrySize.getSizeEurope() : null;
                break;
            case SIZE_EUR_COUNTRY:
                value = "EUR";
                break;
            case SIZE_UK:
                value = countrySize != null ? countrySize.getSizeUk() : null;
                break;
            case SIZE_UK_COUNTRY:
                value = "UK";
                break;
            case COLOR_DESCRIPTION_E:
                value = article.get("plm_color");
                break;
            case SPORTS_CATEGORY_TEXT:
                value = article.get("sports_category_description");
                break;
            case C_ARTICLE_NO:
                value = article.get("article_number");
                break;
            case C_MATERIAL1_UPPER:
                value = materialDTO != null ? materialDTO.getMaterialUpper() : null;
                break;
            case C_MATERIAL2_LINING:
                value = materialDTO != null ? materialDTO.getMaterialLining() : null;
                break;
            case C_MATERIAL4_OUTSOLE:
                if (materialDTO != null && materialDTO.getMaterialOutsole() != null) {
                    String outsole = materialDTO.getMaterialOutsole();
                    if (outsole.equalsIgnoreCase("TPR-Flocking") || outsole.equalsIgnoreCase("TPR - Textile Insert"))
                        value = "TPR";
                    else if (outsole.equalsIgnoreCase("Rubber - Flocking"))
                        value = "Rubber";
                    else if (outsole.equalsIgnoreCase("EVA-Flocking"))
                        value = "EVA";
                    else
                        value = outsole;
                }
                break;
            case C_ARTICLE_DESC:
                value = article.get("model_description");
                break;
            case C_MATERIAL1:
            case C_MATERIAL2:
            case C_MATERIAL3:
            case C_MATERIAL4:
                value = LabellingConstants.ASTERISK;
                break;
            case C_MATERIAL3_INLAYSOLE:
                value = materialDTO != null ? materialDTO.getMaterialInsole() : null;
                break;
            case MADE_IN_CTRY_TXT_SP:
                String spOriginCountry = (String) poItem.get("country_of_origin");
                value = countryMap.get(spOriginCountry) != null ? countryMap.get(spOriginCountry).toUpperCase() : "";
                break;
            case HANGTAG_CODE:
                value = article.get("hangtag_code");
                break;
            case ARTICLE_NO_2:
                value = article.get("article_number");
                break;
            case FACTORY_LINE_2:
                String labelCode = (String) label.get("label_code");
                if ("REETLLARG".equalsIgnoreCase(labelCode)
                        || "REETLSDARG".equalsIgnoreCase(labelCode)
                        || "REETLSARG".equalsIgnoreCase(labelCode)) {
                    if (LabellingConstants.ONE_TIME_CUSTOMER.equalsIgnoreCase((String) customer.get("customer_code"))) {
                        value = StringUtils.isNotEmpty((String) poItem.get("ship_to_customer"))
                                ? poItem.get("ship_to_customer")
                                : poItem.get("sold_to_customer");
                    } else {
                        value = customer.get("customer_code");
                    }
                } else if ("REETLLINC".equalsIgnoreCase(labelCode)) {
                    value = customer.get("customer_code");
                } else {
                    value = poItem.get("factory_code");
                }
                break;
            case PRODUCTION_MONTH:
            case PRODUCTION_YEAR:
                value = poItem.get("last_production_date");
                break;
            case ARTICLE_WIDTH_TEXT_E:
                value = article.get("article_width");
                break;
            case CUSTOMER_NO_2:
                if (LabellingConstants.ONE_TIME_CUSTOMER.equalsIgnoreCase((String) customer.get("customer_code"))) {
                    value = StringUtils.isNotEmpty((String) poItem.get("ship_to_customer"))
                            ? poItem.get("ship_to_customer")
                            : poItem.get("sold_to_customer");
                } else {
                    value = customer.get("customer_code");
                }
                break;
            case FACTORY_SHORT_NAME:
                value = factory.get("short_description");
                break;
            case PO_NO_2:
                value = poItem.get("order_number");
                break;
            case PRODUCT_GROUP:
                value = article.get("product_group_code");
                break;
            case SIZE_11:
                value = "AR";
                break;
            case MADE_IN_CTRY_TEXT_FR:
                String frOriginCountry = (String) poItem.get("country_of_origin");
                value = countryMap.get(frOriginCountry) != null ? countryMap.get(frOriginCountry).toUpperCase() : "";
                break;
            case COLLECTION:
                value = "";
                break;
            case C_MATERIAL2_UPPER:
                value = materialDTO != null ? materialDTO.getMaterialUpper() : null;
                break;
            case C_MATERIAL4_LINING:
            case C_MATERIAL6_LINER:
                value = materialDTO != null ? materialDTO.getMaterialLining() : null;
                break;
            case C_MATERIAL8_OUTSOLE:
                if (materialDTO != null && materialDTO.getMaterialOutsole() != null) {
                    String outsole = materialDTO.getMaterialOutsole();
                    if (outsole.equalsIgnoreCase("TPR-Flocking") || outsole.equalsIgnoreCase("TPR - Textile Insert"))
                        value = "TPR";
                    else if (outsole.equalsIgnoreCase("Rubber - Flocking"))
                        value = "Rubber";
                    else if (outsole.equalsIgnoreCase("EVA-Flocking"))
                        value = "EVA";
                    else
                        value = outsole;
                }
                break;
            case C_ARTICLE_WIDTH_TECH_IND:
                value = article.get("article_width");
                break;
            case SIZE_CL_COUNTRY:
                value = "CL";
                break;
            case SIZE_CL:
                value = countrySize != null ? countrySize.getSizeCl() : null;
                break;
            // VAS fields
            case V_L01_RET_ARTICLE_NO:
                if (MapUtils.isNotEmpty(vasMap) && vasMap.containsKey("L01")) {
                    value = vasMap.get("L01");
                } else if ("RTHAPXST".equalsIgnoreCase((String) label.get("label_code"))
                        || "RTHAIFW".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = article.get("article_number");
                } else {
                    value = vasMap.get("L01");
                }
                break;
            case V_L04_RET_SIZE:
                if (MapUtils.isNotEmpty(vasMap) && vasMap.containsKey("L04")) {
                    value = vasMap.get("L04");
                } else if ("RTHAIFW".equalsIgnoreCase((String) label.get("label_code"))) {
                    String custSize = (String) orderLabelSize.get("customer_size");
                    value = StringUtils.endsWith(custSize, ".5")
                            ? StringUtils.join(StringUtils.removeEnd(custSize, ".5"), "H")
                            : custSize;
                } else {
                    value = vasMap.get("L04");
                }
                break;
            case V_L05_RET_PRICE:
                value = vasMap.get("L05");
                break;
            case V_L20_RET_EAN_UPC_CODE:
                if (MapUtils.isNotEmpty(vasMap) && vasMap.containsKey("L20")) {
                    value = vasMap.get("L20");
                } else if ("RTHAPXST".equalsIgnoreCase((String) label.get("label_code"))
                        || "RTHAIFW".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = StringUtils.isNotEmpty((String) orderLabelSize.get("ean_bar_code"))
                            ? orderLabelSize.get("ean_bar_code")
                            : orderLabelSize.get("upc_bar_code");
                } else {
                    value = vasMap.get("L20");
                }
                break;
            case V_L70_GENERIC_FIELD_1:
                if (MapUtils.isNotEmpty(vasMap) && vasMap.containsKey("L70")) {
                    value = vasMap.get("L70");
                } else if ("RTHAIFW".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = article.get("product_group_description");
                } else if ("RVNHSVHT-1".equalsIgnoreCase((String) label.get("label_code"))) {
                    String vOriginCountry = (String) poItem.get("country_of_origin");
                    value = countryMap.get(vOriginCountry) != null ? countryMap.get(vOriginCountry).toUpperCase() : "";
                } else if ("RTHAPXST".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = article.get("division_description");
                } else {
                    value = vasMap.get("L70");
                }
                break;
            case V_L73_GENERIC_FIELD_4:
                if (MapUtils.isNotEmpty(vasMap) && vasMap.containsKey("L73")) {
                    value = vasMap.get("L73");
                } else if ("RCRCTHAIHT".equalsIgnoreCase((String) label.get("label_code"))
                        || "RTHAIFW".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = poItem.get("last_production_date");
                } else {
                    value = vasMap.get("L73");
                }
                break;
            case V_L75_GENERIC_FIELD_6:
                if (MapUtils.isNotEmpty(vasMap) && vasMap.containsKey("L75")) {
                    value = vasMap.get("L75");
                } else if ("RCRCTHAIHT".equalsIgnoreCase((String) label.get("label_code"))
                        || "RTHAIFW".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = "ONE";
                } else {
                    value = vasMap.get("L75");
                }
                break;
            case ARTICLE_NAME:
                value = article.get("model_description");
                break;
            case V_L71_GENERIC_FIELD_2:
                if (MapUtils.isNotEmpty(vasMap) && vasMap.containsKey("L71")) {
                    value = vasMap.get("L71");
                } else if ("RVNHSVHT-1".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = article.get("sports_category_description");
                } else if ("RCRCTHAIHT".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = article.get("division_description");
                } else {
                    value = vasMap.get("L71");
                }
                break;
            case GENDER_AGE_GROUP_ENG:
            case GENDER_AGE_GROUP_SP:
            case GENDER:
                value = article.get("gender_age_main");
                break;
            case ARTICLE_BARCODE:
                if (StringUtils.equals(countryMap.get(poItem.get("ship_to_country") + "_barcode"),
                        LabellingConstants.UPC)) {
                    value = orderLabelSize.get("upc_bar_code");
                } else {
                    value = StringUtils.isNotEmpty((String) orderLabelSize.get("ean_bar_code"))
                            ? orderLabelSize.get("ean_bar_code")
                            : orderLabelSize.get("upc_bar_code");
                }
                break;
            case COLORWAY_NAME_E:
                value = article.get("plm_color");
                break;
            case SPORTS_CATEGORY_TEXT_SP:
            case SPORTS_CATEGORY_TEXT_F:
                value = article.get("sports_category_description");
                break;
            case C_CURRENCY:
                value = poItem.get("currency");
                break;
            case C_PRICE:
                if (poItem.get("retail_price") != null
                        && LabellingConstants.RETAIL_PRICE.equalsIgnoreCase((String) poItem.get("retail_price"))) {
                    value = "";
                } else {
                    value = poItem.get("retail_price");
                }
                break;
            case V_L07_RET_CURRENCY:
                if ("CSUSMJSBL".equalsIgnoreCase((String) label.get("label_code"))
                        || "CSUSFFCL".equalsIgnoreCase((String) label.get("label_code"))
                        || "CSUSKACL".equalsIgnoreCase((String) label.get("label_code"))
                        || "CSUS2PR".equalsIgnoreCase((String) label.get("label_code"))
                        || "CSUSKO".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = "USD";
                } else {
                    value = vasMap.get("L07");
                }
                break;
            case V_L80_GENERIC_FIELD_11:
                if (MapUtils.isNotEmpty(vasMap) && vasMap.containsKey("L80")) {
                    value = vasMap.get("L80");
                } else if ("CSUSFFCL".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = article.get("product_fit");
                } else {
                    value = vasMap.get("L80");
                }
                break;
            case V_L81_GENERIC_FIELD_12:
                if (MapUtils.isNotEmpty(vasMap) && vasMap.containsKey("L81")) {
                    value = vasMap.get("L81");
                } else if ("CSUSFFCL".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = orderLabelSize.get("customer_size");
                } else {
                    value = vasMap.get("L81");
                }
                break;
            case C_PRICE_ORDER:
            case C_ARTICLE_NO_ORDER:
            case C_CLASS_PO:
            case C_CUSTOM_CODE:
            case C_DATE_PO:
            case C_DEPARTMENT:
            case C_FW_CATEGORY:
            case C_US_COL_PO:
                value = StringUtils.EMPTY;
                break;
            case COLOR_DESCRIPTION_F:
                value = article.get("color_combination_long");
                break;
            case ARTICLE_WIDTH_E:
                value = article.get("article_width");
                break;
            case BOX_ID_TEXT:
            case CUSTOMER_NAME_TEXT:
            case DEPT_TEXT:
            case DEPARTMENT:
            case CLASS_TEXT:
            case CLASS_PO:
            case SUB_TEXT:
            case C_US_SUB:
            case ARTICLE_NO_TEXT:
            case CUSTOMER_TEXT:
                value = StringUtils.EMPTY;
                break;
            case V_L03_RET_COLOR:
                if (vasMap.containsKey("L03A")) {
                    value = vasMap.get("L03A");
                } else if (vasMap.containsKey("L03B")) {
                    value = vasMap.get("L03B");
                } else {
                    value = StringUtils.EMPTY;
                }
                break;
            case V_L06_RET_SALES_PRICE:
                value = vasMap.get("L06");
                break;
            case ARTICLE_DESC:
                value = article.get("model_description");
                break;
            case MODEL_NO:
                value = article.get("model_num");
                break;
            case PRODUCT_GROUP_NAME_F:
                value = article.get("product_group_description");
                break;
            case V_L02_RET_ARTICLE_DESC:
                if (MapUtils.isNotEmpty(vasMap) && vasMap.containsKey("L02")) {
                    value = vasMap.get("L02");
                } else if ("RVNHSVHT-1".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = article.get("model_description");
                } else {
                    value = vasMap.get("L02");
                }
                break;
            case V_L32_RET_GENDER:
                if (MapUtils.isNotEmpty(vasMap) && vasMap.containsKey("L32")) {
                    value = vasMap.get("L32");
                } else if ("RVNHSVHT-1".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = article.get("gender_age_main");
                } else {
                    value = vasMap.get("L32");
                }
                break;
            case V_L72_GENERIC_FIELD_3:
                if (MapUtils.isNotEmpty(vasMap) && vasMap.containsKey("L72")) {
                    value = vasMap.get("L72");
                } else if ("RVNHSVHT-1".equalsIgnoreCase((String) label.get("label_code"))) {
                    value = "YES";
                } else {
                    value = vasMap.get("L72");
                }
                break;
            case FACTORY_ADDRESS_2:
                value = factory.get("factory_address2");
                break;
            case FACTORY_ADDRESS_3:
                value = factory.get("factory_address3");
                break;
            case FACTORY_NAME:
                value = factory.get("name");
                break;
            case DIVISION_CODE:
                value = poItem.get("division_code");
                break;
            case SIZE_BR:
                value = countrySize != null ? countrySize.getSizeBr() : null;
                break;
            case SIZE_BR_COUNTRY:
                value = "BR";
                break;
            case V_L09_RET_DEPARTMENT_NO:
                value = vasMap.get("L09");
                break;
            case V_L79_GENERIC_FIELD_10:
                value = vasMap.get("L79");
                break;
            case SEASON_CODE:
            case COO:
            case SIZEPARTS_MASTER1:
                value = StringUtils.EMPTY;
                break;
            case FACTORY_CODE:
                value = poItem.get("factory_code");
                break;
            case V_L21_RET_CATEGORY:
                value = vasMap.get("L21");
                break;
            case V_L74_GENERIC_FIELD_5:
                value = vasMap.get("L74");
                break;
            case V_L76_GENERIC_FIELD_7:
                value = vasMap.get("L76");
                break;
            case V_L77_GENERIC_FIELD_8:
                value = vasMap.get("L77");
                break;
            case V_L82_GENERIC_FIELD_13:
                value = vasMap.get("L82");
                break;
            case STYLE:
                value = article.get("article_number");
                break;
            case V_PRICE_AU:
                value = vasMap.get("V_PRICE_AU");
                break;
            case V_PRICE_NZ:
                value = vasMap.get("V_PRICE_NZ");
                break;
            case TAIWAN_LOCAL_SYSTEM_CODE:
                value = vasMap.get("TAIWAN");
                break;
            case PRICE_EU:
            case PRICE_PT:
            case TAX_TEXT:
            case MRP_TEXT:
            case NFS_TEXT:
            case C_FW_CAT:
            case V_L78_GENERIC_FIELD_9:
            case FIBER:
            case EXTRA_CARE_ID_370:
            case FIBER_CONTENT:
            case GROUND_COL:
            case TEXT_COL:
            case CI_CI_ITEM:
            case LF_CODE:
            case IMPORTER_ADD:
            case SHOE_LOGO:
            case STANDARD_CODE:
            case PRODUCT_CLASS:
            case SAFETY_STANDARD:
            case ITEM_NR:
            case IMAGE:
            case EPCIN_LOGO:
            case LEATHER_LOGO:
            case FIBER_1:
            case PERCENTAGE1:
            case FIBER_2:
            case PERCENTAGE2:
            case FIBER_3:
            case PERCENTAGE3:
            case K3L_NUMBER:
            case FIBER_4:
            case PERCENTAGE4:
            case FIBER_5:
            case PERCENTAGE5:
            case FACTORY_TELEPHONE:
            case PRICE_PLN:
            case PRICE_BGN:
            case PRICE_LEI:
            case PRICE_CZK:
            case PRICE_UKR:
            case PRICE_RSD:
            case PRICE_HUF:
            case PRODUCT_TYPE:
            case QR_CODE:
            case SIZE_RANGE:
            case COLOUR_BAR:
            case LOGO:
            case RETAIL_PRICE:
                value = StringUtils.EMPTY;
                break;
            case C_CUST_COLOR:
                value = article.get("plm_color");
                break;
            case RN_NUMBER:
                value = LabellingConstants.RN_NUMBER_69421;
                break;
            case IMPORTER:
                value = LabellingConstants.REEBOK;
                break;
            case NRF_COLOR_CODE:
                value = article.get("nrf_color_code");
                break;
            case PRODUCT_NR:
                value = article.get("article_number");
                break;
            case UPC:
                value = orderLabelSize.get("upc_bar_code");
                break;
            default:
                value = "";
        }

        // Create a mock LabelLayout object for validation
        MockLabelLayout layout = new MockLabelLayout(fieldLength, fieldType, fieldFormat, mandatory, isLut, labelIsLut);
        return validateAndTransformFieldCode(value, layout);
    }

    /**
     * Validate and transform field code value
     */
    private String validateAndTransformFieldCode(Object value, MockLabelLayout labelLayout)
            throws InvalidFieldTypeException, InvalidFieldLengthException, MandatoryFieldMissingException {

        String validatedResult = "";

        if (mandatoryFieldCheck(labelLayout)) {
            if (ObjectUtils.isEmpty(value)) {
                throw new MandatoryFieldMissingException(
                        StringUtils.join("Required field is missing"));
            }
        } else {
            if (labelLayout.getIsLut().equals("Y") && labelLayout.getLabelIsLut().equals("Y")) {
                return StringUtils.rightPad(LabellingConstants.EMPTY_STRING, LabellingConstants.FIELD_LENGTH,
                        LabellingConstants.EMPTY_STRING);
            } else if (ObjectUtils.isEmpty(value)) {
                return StringUtils.rightPad(LabellingConstants.EMPTY_STRING, labelLayout.getFieldLength(),
                        LabellingConstants.EMPTY_STRING);
            }
        }

        if (labelLayout.getFieldType().equalsIgnoreCase("DT")) {
            if (value instanceof Date) {
                if (labelLayout.getFieldFormat().equalsIgnoreCase(DateFormats.yyyyMMdd.toString())) {
                    validatedResult = StringUtils.rightPad(
                            StringUtils.trimToEmpty(DateUtil.convertUtilDateToStringYYYMMDD((Date) value)),
                            labelLayout.getFieldLength(), LabellingConstants.EMPTY_STRING);
                } else if (labelLayout.getFieldFormat().equalsIgnoreCase(DateFormats.HHmmss.toString())) {
                    validatedResult = StringUtils.rightPad(
                            StringUtils.trimToEmpty(DateUtil.convertUtilDateToStringHHMMSS((Date) value)),
                            labelLayout.getFieldLength(), LabellingConstants.EMPTY_STRING);
                } else if (labelLayout.getFieldFormat().equalsIgnoreCase(DateFormats.MM.toString())) {
                    validatedResult = StringUtils.rightPad(
                            StringUtils.trimToEmpty(DateUtil.convertUtilDateToStringMM((Date) value)),
                            labelLayout.getFieldLength(), LabellingConstants.EMPTY_STRING);
                } else if (labelLayout.getFieldFormat().equalsIgnoreCase(DateFormats.yy.toString())) {
                    validatedResult = StringUtils.rightPad(
                            StringUtils.trimToEmpty(DateUtil.convertUtilDateToStringyy((Date) value)),
                            labelLayout.getFieldLength(), LabellingConstants.EMPTY_STRING);
                }
            } else {
                throw new InvalidFieldTypeException(StringUtils.join("FieldType doesnt match with the expected one"));
            }

        } else if (labelLayout.getFieldType().equalsIgnoreCase("N")) {
            if (value instanceof Integer || value instanceof Long || value instanceof Float
                    || value instanceof String) {
                if (labelLayout.getFieldLength() >= value.toString().length()) {
                    log.debug("field length:{}", labelLayout.getFieldLength());
                    validatedResult = StringUtils.rightPad(StringUtils.trimToEmpty(value.toString()),
                            labelLayout.getFieldLength(), LabellingConstants.EMPTY_STRING);
                    log.debug("validated result field length:{}", validatedResult);
                } else {
                    throw new InvalidFieldLengthException(
                            StringUtils.join("FieldLength is more than the expected one"));
                }
            }
        } else if (labelLayout.getFieldType().equalsIgnoreCase("AN")) {
            if (value instanceof String || value instanceof Integer || value instanceof Long
                    || value instanceof Float) {
                if (labelLayout.getFieldLength() >= value.toString().length()) {
                    validatedResult = StringUtils.rightPad(StringUtils.trimToEmpty(value.toString()),
                            labelLayout.getFieldLength(), LabellingConstants.EMPTY_STRING);
                } else {
                    throw new InvalidFieldLengthException(
                            StringUtils.join("FieldLength is more than the expected one"));
                }
            }
        } else if (labelLayout.getFieldType().equalsIgnoreCase("A")) {
            if (value instanceof String || value instanceof Integer || value instanceof Long
                    || value instanceof Float) {
                if (labelLayout.getFieldLength() >= value.toString().length()) {
                    validatedResult = StringUtils.rightPad(StringUtils.trimToEmpty(value.toString()),
                            labelLayout.getFieldLength(), LabellingConstants.EMPTY_STRING);
                } else {
                    throw new InvalidFieldLengthException(
                            StringUtils.join("FieldLength is more than the expected one"));
                }
            }
        } else {
            throw new InvalidFieldTypeException(StringUtils.join("FieldType doesnt match with the expected one"));
        }

        return validatedResult;

    }

    private boolean mandatoryFieldCheck(MockLabelLayout labelLayout) {
        return labelLayout.getMandatory().equalsIgnoreCase("Y") ? true : false;
    }

    /**
     * Mock LabelLayout class to replace JPA entity
     */
    private static class MockLabelLayout {
        private int fieldLength;
        private String fieldType;
        private String fieldFormat;
        private String mandatory;
        private String isLut;
        private String labelIsLut;

        public MockLabelLayout(int fieldLength, String fieldType, String fieldFormat, String mandatory, String isLut,
                String labelIsLut) {
            this.fieldLength = fieldLength;
            this.fieldType = fieldType;
            this.fieldFormat = fieldFormat;
            this.mandatory = mandatory;
            this.isLut = isLut;
            this.labelIsLut = labelIsLut;
        }

        public int getFieldLength() {
            return fieldLength;
        }

        public String getFieldType() {
            return fieldType;
        }

        public String getFieldFormat() {
            return fieldFormat;
        }

        public String getMandatory() {
            return mandatory;
        }

        public String getIsLut() {
            return isLut;
        }

        public String getLabelIsLut() {
            return labelIsLut;
        }
    }
}
