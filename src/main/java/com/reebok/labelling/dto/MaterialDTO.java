package com.reebok.labelling.dto;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

@Setter
@Getter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class MaterialDTO implements Serializable {
    private static final long serialVersionUID = 1L;
    private String material1;
    private String material2;
    private String material3;
    private String material4;
    private String material5;
    private String material6;
    private String material7;
    private String material8;
    private String material9;
    private String materialUpper;
    private String materialLining;
    private String materialInsole;
    private String materialOutsole;
    private String pictogram1;
    private String pictogram2;
    private String pictogram3;
    private String pictogram4;
    private String pictogram5;
    private String pictogram6;
    private String pictogram7;
    private String pictogram8;
    private String pictogram9;
}
