package io.github.svikhyatha.redtrace.github;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the GitHub App, read from environment variables (see application.properties). The private key and
 * the webhook secret are never written to a file in the repository and never printed: toString leaves them out.
 */
@ConfigurationProperties("redtrace.github")
public record GitHubAppProperties(String appId, String privateKey, String webhookSecret, String apiUrl) {

    public GitHubAppProperties {
        if (apiUrl == null || apiUrl.isBlank()) {
            apiUrl = "https://api.github.com";
        }
    }

    /** False when any setting is missing. The webhook endpoint is then switched off. */
    public boolean configured() {
        return notBlank(appId) && notBlank(privateKey) && notBlank(webhookSecret);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    @Override
    public String toString() {
        return "GitHubAppProperties[appId=" + appId + ", apiUrl=" + apiUrl + ", configured=" + configured() + "]";
    }
}
