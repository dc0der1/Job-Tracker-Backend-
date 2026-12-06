package com.example.jobTracker.entities;

/**
 * The background of a column's name chip. New columns take the next one in
 * this order; the first four match the colours columns had before they could
 * be picked.
 */
public enum ColumnColor {
    BLUE,
    YELLOW,
    GREEN,
    PURPLE,
    ORANGE,
    PINK,
    RED,
    BROWN,
    GRAY,
    BLACK,
    WHITE;

    /** The colour a column at this position gets by default. */
    public static ColumnColor forPosition(int position) {
        ColumnColor[] all = values();
        return all[Math.floorMod(position, all.length)];
    }
}
