package com.wikmind.worker.extraction;

final class Versions {

    private Versions() {
    }

    static String of(Class<?> type) {
        String version = type.getPackage().getImplementationVersion();
        return version != null ? version : "unknown";
    }
}
