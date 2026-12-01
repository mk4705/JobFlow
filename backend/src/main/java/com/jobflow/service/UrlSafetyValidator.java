package com.jobflow.service;

import com.jobflow.config.JobFlowProperties;
import com.jobflow.exception.BadRequestException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Validates HTTP health-check targets against configured public host allowlists and blocks
 * SSRF destinations (localhost, loopback, private networks, and link-local/cloud metadata IPs).
 */
@Component
public class UrlSafetyValidator {

    private final JobFlowProperties properties;

    public UrlSafetyValidator(JobFlowProperties properties) {
        this.properties = properties;
    }

    /**
     * Validates syntax, scheme, and allowlist without performing DNS resolution (used on job creation).
     */
    public URI validateSyntaxAndAllowlist(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new BadRequestException("targetUrl is required for HEALTH_CHECK jobs");
        }
        URI uri;
        try {
            uri = new URI(rawUrl.trim());
        } catch (URISyntaxException ex) {
            throw new BadRequestException("Invalid URL syntax: " + ex.getMessage());
        }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new BadRequestException("Only http and https URLs are permitted for HEALTH_CHECK jobs");
        }

        if (uri.getUserInfo() != null) {
            throw new BadRequestException("Credentials in health-check URLs are not permitted");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new BadRequestException("Health-check URL must include a valid hostname");
        }
        String normalizedHost = host.toLowerCase(Locale.ROOT);

        if (isObviouslyLocalHostname(normalizedHost)) {
            throw new BadRequestException("Localhost and internal hostnames are not permitted");
        }

        List<String> allowedHosts = properties.getHealthCheck().getAllowedHostList().stream()
                .map(h -> h.toLowerCase(Locale.ROOT))
                .toList();

        boolean hostAllowed = allowedHosts.stream().anyMatch(entry ->
                normalizedHost.equals(entry) || normalizedHost.endsWith("." + entry));

        if (!hostAllowed) {
            throw new BadRequestException(
                    "Host '" + normalizedHost + "' is not in the approved health-check host allowlist: " + allowedHosts);
        }

        return uri;
    }

    /**
     * Full validation including DNS resolution check to prevent private/loopback/metadata SSRF,
     * including unsafe redirect destinations.
     */
    public URI validateForExecution(String rawUrl) {
        URI uri = validateSyntaxAndAllowlist(rawUrl);
        String host = uri.getHost();
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                throw new BadRequestException("Could not resolve host: " + host);
            }
            for (InetAddress address : addresses) {
                if (isBlockedAddress(address)) {
                    throw new BadRequestException(
                            "Resolved IP address for host '" + host + "' falls inside a blocked private/local network");
                }
            }
        } catch (UnknownHostException ex) {
            throw new BadRequestException("Unable to resolve host '" + host + "': " + ex.getMessage());
        }
        return uri;
    }

    private boolean isObviouslyLocalHostname(String host) {
        return host.equals("localhost")
                || host.endsWith(".localhost")
                || host.endsWith(".local")
                || host.endsWith(".internal")
                || host.equals("metadata.google.internal");
    }

    static boolean isBlockedAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            int first = bytes[0] & 0xFF;
            int second = bytes[1] & 0xFF;
            // 100.64.0.0/10 carrier-grade NAT, 169.254.0.0/16 cloud metadata, 0.0.0.0/8, 127.0.0.0/8
            if (first == 0 || first == 10 || first == 127) {
                return true;
            }
            if (first == 169 && second == 254) {
                return true;
            }
            if (first == 172 && second >= 16 && second <= 31) {
                return true;
            }
            if (first == 192 && second == 168) {
                return true;
            }
            if (first == 100 && second >= 64 && second <= 127) {
                return true;
            }
        } else if (address instanceof Inet6Address) {
            // fc00::/7 Unique local IPv6 addresses
            int first = bytes[0] & 0xFF;
            if ((first & 0xFE) == 0xFC) {
                return true;
            }
        }
        return false;
    }
}
