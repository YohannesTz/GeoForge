package com.github.yohannestz.geoforge.mock;

public final class MockLocationNotAllowedException extends SecurityException {
    public MockLocationNotAllowedException() {
        super("GeoForge is not selected as the mock location app in Developer options");
    }
}
