package edu.zjut.edushare.resource.model;

import java.time.LocalTime;

public record Resource(Long id, String name, String type, Long orgId, boolean enabled,
                       Integer totalStock, Integer capacity, LocalTime openTime, LocalTime closeTime,
                       Long categoryId, String categoryName) {}
