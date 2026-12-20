package com.gadatiaamaan.steadyhook.sending;

import com.gadatiaamaan.steadyhook.config.SteadyHookProperties;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.springframework.stereotype.Component;

/**
 * Keeps webhooks away from internal services. Endpoint addresses come from users, so without this
 * someone could point one at a private server and have SteadyHook call it for them.
 *
 * <p>The HTTP client looks up addresses through this class. The address that is checked is the address
 * that is used, so a domain can't pass the check and then switch to a private address.
 */
@Component
public class AddressGuard implements DnsResolver {

    private final boolean allowPrivateNetworks;

    public AddressGuard(SteadyHookProperties properties) {
        this.allowPrivateNetworks = properties.allowPrivateNetworks();
    }

    /** Checks what can be known before connecting. The address itself is checked on every request. */
    public void checkUrl(String url) {
        URI uri = parse(url);
        boolean isHttps = "https".equalsIgnoreCase(uri.getScheme());
        boolean isHttp = "http".equalsIgnoreCase(uri.getScheme());
        if (!isHttps && !(isHttp && allowPrivateNetworks)) {
            throw new IllegalArgumentException("url must start with https://");
        }
        if (uri.getHost() == null || uri.getUserInfo() != null) {
            throw new IllegalArgumentException("url must have a host, and can't include a username or password");
        }
    }

    private static URI parse(String url) {
        try {
            return new URI(url);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("url is not a valid address");
        }
    }

    @Override
    public InetAddress[] resolve(String host) throws UnknownHostException {
        InetAddress[] addresses = SystemDefaultDnsResolver.INSTANCE.resolve(host);
        if (!allowPrivateNetworks) {
            for (InetAddress address : addresses) {
                if (!isPublic(address)) {
                    throw new UnknownHostException("Private network addresses are not allowed");
                }
            }
        }
        return addresses;
    }

    @Override
    public String resolveCanonicalHostname(String host) throws UnknownHostException {
        return SystemDefaultDnsResolver.INSTANCE.resolveCanonicalHostname(host);
    }

    static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        return address instanceof Inet4Address ? isPublicIpv4(bytes) : isPublicIpv6(bytes);
    }

    private static boolean isPublicIpv4(byte[] bytes) {
        int first = bytes[0] & 0xff;
        int second = bytes[1] & 0xff;
        int third = bytes[2] & 0xff;
        boolean thisNetwork = first == 0;
        boolean carrierNetwork = first == 100 && second >= 64 && second <= 127;
        boolean protocolAssignments = first == 192 && second == 0 && third == 0;
        boolean benchmarking = first == 198 && (second == 18 || second == 19);
        boolean reserved = first >= 240;
        return !(thisNetwork || carrierNetwork || protocolAssignments || benchmarking || reserved);
    }

    /** Public IPv6 addresses start with 2 or 3. 2002::/16 is left out because it can wrap a private IPv4 address. */
    private static boolean isPublicIpv6(byte[] bytes) {
        boolean globalUnicast = (bytes[0] & 0xe0) == 0x20;
        boolean wrapsIpv4 = bytes[0] == 0x20 && bytes[1] == 0x02;
        return globalUnicast && !wrapsIpv4;
    }
}
