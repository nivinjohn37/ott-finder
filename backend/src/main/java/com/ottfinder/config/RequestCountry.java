package com.ottfinder.config;

/** The country the current request is for. Only India and Australia are served. */
public final class RequestCountry {

    public static final String AU = "AU";
    public static final String IN = "IN";

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private RequestCountry() {}

    public static String of(String region) {
        return IN.equalsIgnoreCase(region) ? IN : AU;
    }

    /** Only valid on the request thread: read it before handing work to another thread. */
    public static String current() {
        String country = CURRENT.get();
        return country != null ? country : AU;
    }

    static void set(String region) {
        CURRENT.set(of(region));
    }

    static void clear() {
        CURRENT.remove();
    }
}
