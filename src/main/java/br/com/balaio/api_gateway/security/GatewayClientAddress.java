package br.com.balaio.api_gateway.security;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;

final class GatewayClientAddress {
    static final String HEADER = "X-Balaio-Client-Ip";
    private static final int MAX_FORWARDED_HOPS = 32;
    private static final Pattern IPV4_LITERAL = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
    private static final Pattern IPV6_LITERAL = Pattern.compile("[0-9A-Fa-f:.]*:[0-9A-Fa-f:.]*");

    private final List<AddressRange> trustedProxies;

    GatewayClientAddress(String additionalTrustedProxies) {
        List<AddressRange> ranges = new ArrayList<>();
        if (additionalTrustedProxies != null) {
            for (String item : additionalTrustedProxies.split(",")) {
                if (!item.isBlank()) {
                    ranges.add(AddressRange.parse(item.strip()));
                }
            }
        }
        this.trustedProxies = List.copyOf(ranges);
    }

    static GatewayClientAddress onlyPrivateNetworks() {
        return new GatewayClientAddress("");
    }

    String resolve(HttpServletRequest request) {
        InetAddress closest = literal(request.getRemoteAddr());
        if (closest == null) {
            return null;
        }
        List<String> chain = forwardedChain(request);
        for (int index = chain.size() - 1; index >= 0 && trusted(closest); index--) {
            InetAddress hop = literal(chain.get(index));
            if (hop == null) {
                break;
            }
            closest = hop;
        }
        return closest.getHostAddress();
    }

    private boolean trusted(InetAddress address) {
        return address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                || address.isAnyLocalAddress() || uniqueLocalIpv6(address)
                || trustedProxies.stream().anyMatch(range -> range.contains(address));
    }

    private static boolean uniqueLocalIpv6(InetAddress address) {
        return address instanceof Inet6Address && (address.getAddress()[0] & 0xfe) == 0xfc;
    }

    private static List<String> forwardedChain(HttpServletRequest request) {
        List<String> chain = new ArrayList<>();
        for (String header : Collections.list(request.getHeaders("X-Forwarded-For"))) {
            for (String hop : header.split(",")) {
                chain.add(hop.strip());
            }
        }
        return chain.size() > MAX_FORWARDED_HOPS ? chain.subList(chain.size() - MAX_FORWARDED_HOPS, chain.size()) : chain;
    }

    static InetAddress literal(String value) {
        if (value == null) {
            return null;
        }
        String candidate = value.strip();
        if (candidate.startsWith("[") && candidate.endsWith("]")) {
            candidate = candidate.substring(1, candidate.length() - 1);
        }
        if (candidate.isEmpty() || candidate.length() > 45
                || !(IPV4_LITERAL.matcher(candidate).matches() || IPV6_LITERAL.matcher(candidate).matches())) {
            return null;
        }
        try {
            return InetAddress.ofLiteral(candidate);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private record AddressRange(byte[] network, int prefixLength) {
        static AddressRange parse(String cidr) {
            int slash = cidr.indexOf('/');
            InetAddress address = literal(slash < 0 ? cidr : cidr.substring(0, slash));
            if (address == null) {
                throw GatewaySecurityProperties.invalidConfiguration();
            }
            int maxLength = address.getAddress().length * 8;
            int prefix;
            try {
                prefix = slash < 0 ? maxLength : Integer.parseInt(cidr.substring(slash + 1));
            } catch (NumberFormatException invalid) {
                throw GatewaySecurityProperties.invalidConfiguration();
            }
            if (prefix < 0 || prefix > maxLength) {
                throw GatewaySecurityProperties.invalidConfiguration();
            }
            return new AddressRange(address.getAddress(), prefix);
        }

        boolean contains(InetAddress address) {
            byte[] candidate = address.getAddress();
            if (candidate.length != network.length) {
                return false;
            }
            int fullBytes = prefixLength / 8;
            for (int index = 0; index < fullBytes; index++) {
                if (candidate[index] != network[index]) {
                    return false;
                }
            }
            int remainingBits = prefixLength % 8;
            if (remainingBits == 0) {
                return true;
            }
            int mask = (0xff << (8 - remainingBits)) & 0xff;
            return (candidate[fullBytes] & mask) == (network[fullBytes] & mask);
        }
    }
}
