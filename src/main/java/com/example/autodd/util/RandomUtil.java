package com.example.autodd.util;

import java.util.concurrent.ThreadLocalRandom;

public class RandomUtil {

    public static int nextInt(int min, int max) {
        if (min > max) return min;
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }

    public static double nextDouble(double min, double max) {
        if (min > max) return min;
        return ThreadLocalRandom.current().nextDouble(min, max);
    }
}
