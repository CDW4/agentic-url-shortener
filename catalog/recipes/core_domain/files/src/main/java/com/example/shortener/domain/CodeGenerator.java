package com.example.shortener.domain;

/** Produces candidate short codes. An interface so tests can force collisions. */
@FunctionalInterface
public interface CodeGenerator {

    String next(int length);
}
