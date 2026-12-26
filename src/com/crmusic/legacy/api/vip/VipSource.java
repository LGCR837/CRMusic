package com.crmusic.legacy.api.vip;

public interface VipSource {

    String id();

    String name();

    String resolve(long songId, int brKbps);
}
