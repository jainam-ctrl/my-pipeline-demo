package com.reebok.labelling.enums;

public enum DateFormats {

    MM_dd_YYYY_HH_mm {
        @Override
        public String toString() {
            return "MM-dd-YYYY HH:mm";
        }
    },
    yyyy_MM_dd {
        @Override
        public String toString() {
            return "yyyy-MM-dd";
        }
    },
    yyyy_MM_ddT_HH_mm_ss_SSSZ {
        @Override
        public String toString() {
            return "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'";
        }
    },
    yyyy_MM_dd_HH_mm_ss {
        @Override
        public String toString() {
            return "yyyy-MM-dd HH:mm:ss";
        }
    },
    MM_dd_yyyy_HH_mm {
        @Override
        public String toString() {
            return "MM-dd-yyyy HH:mm";
        }
    },
    dd_mmm_yy_HH_mm {
        @Override
        public String toString() {
            return "dd-MMM-yy HH:mm";
        }
    },
    yyyy_MM_ddT_HH_mm_ss_SSS {
        @Override
        public String toString() {
            return "yyyyMMddHHmmssSSS";
        }
    },

    yyyyMMddHHmmss {
        @Override
        public String toString() {
            return "yyyyMMddHHmmss";
        }
    },

    yyyyMMdd {
        @Override
        public String toString() {
            return "yyyyMMdd";
        }
    },

    HHmmss {
        @Override
        public String toString() {
            return "HHmmss";
        }
    },

    MM {
        @Override
        public String toString() {
            return "MM";
        }
    },

    yy {
        @Override
        public String toString() {
            return "yy";
        }
    }

}
