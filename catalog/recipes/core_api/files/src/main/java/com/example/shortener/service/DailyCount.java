package com.example.shortener.service;

import java.time.LocalDate;

public record DailyCount(LocalDate date, long clicks) {}
