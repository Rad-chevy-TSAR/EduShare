package edu.zjut.edushare.resource.model;

import java.time.LocalTime;

public record ResourceForm(String name, String type, Long categoryId, Integer totalStock,
                           Integer capacity, LocalTime openTime, LocalTime closeTime) {}
