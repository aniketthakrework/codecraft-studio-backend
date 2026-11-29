package com.algocraft.codecraft.model;

/** When one word of narration is spoken, relative to the start of its audio file. */
public record WordTiming(String word, long startMs, long endMs) {}
