package com.billing.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.gateway")
public class GatewayProperties {

    private String jwtSecret;
    private String blacklistPrefix = "blacklist:jti:";
    private boolean redisFailOpen = false;

    public String getJwtSecret() {
        return jwtSecret;
    }

    public void setJwtSecret(String jwtSecret) {
        this.jwtSecret = jwtSecret;
    }

    public String getBlacklistPrefix() {
        return blacklistPrefix;
    }

    public void setBlacklistPrefix(String blacklistPrefix) {
        this.blacklistPrefix = blacklistPrefix;
    }

    public boolean isRedisFailOpen() {
        return redisFailOpen;
    }

    public void setRedisFailOpen(boolean redisFailOpen) {
        this.redisFailOpen = redisFailOpen;
    }
}
