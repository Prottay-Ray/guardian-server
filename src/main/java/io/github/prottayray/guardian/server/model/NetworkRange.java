package io.github.prottayray.guardian.server.model;

import java.math.BigInteger;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;
import java.util.regex.Pattern;

/*
 * A range of IPv4 or IPv6 addresses, such as 10.0.0.0/8. A single address is a range of one.
 * An IPv4 address that is written as an IPv6 address, such as ::ffff:10.0.0.1, is the same as the IPv4 address.
 */
public record NetworkRange(InetAddress firstAddress, int prefixLength) {

    private static final String IPV4_PART = "(25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])";
    private static final Pattern IPV4 = Pattern.compile(IPV4_PART + "(\\." + IPV4_PART + "){3}");
    // Only the second part can have more colons. Otherwise the time would grow with the square of their number.
    private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F.]*:[0-9a-fA-F:.]*");
    private static final Pattern ZEROS = Pattern.compile("(^|:)0(:0)+(:|$)");
    private static final Pattern PREFIX_LENGTH = Pattern.compile("[0-9]{1,3}");
    private static final int IPV4_BITS = 32;
    private static final int IPV6_BITS = 128;
    private static final int IPV6_CLIENT_BITS = 64;

    // Spring uses this method to read ranges from the configuration.
    public static NetworkRange of(String text) {
        int slash = text.indexOf('/');
        String address = slash < 0 ? text : text.substring(0, slash);
        InetAddress first = parseAddress(address)
                .orElseThrow(() -> new IllegalArgumentException("\"" + address + "\" is not an IP address"));
        int length = slash < 0 ? bitsOf(first) : parseLength(text.substring(slash + 1), address, first);
        InetAddress start = withoutHostBits(first, length);
        if (!start.equals(first)) {
            throw new IllegalArgumentException("%s is inside a range. Use %s/%d for the range or %s for the address"
                    .formatted(text, format(start), length, format(first)));
        }
        return new NetworkRange(first, length);
    }

    // Empty for everything that is not an address. A name is never looked up.
    public static Optional<InetAddress> parseAddress(String text) {
        if (!IPV4.matcher(text).matches() && !IPV6.matcher(text).matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(InetAddress.getByName(text));
        } catch (UnknownHostException exception) {
            return Optional.empty();
        }
    }

    // Without ranges, every address is allowed.
    public static boolean allows(Collection<NetworkRange> ranges, String address) {
        // An address of the local network can name the interface it was seen on, as in fe80::1%eth0.
        return ranges.isEmpty()
                || parseAddress(address.replaceFirst("%.*", ""))
                        .filter(parsed -> ranges.stream().anyMatch(range -> range.contains(parsed)))
                        .isPresent();
    }

    // Who counts as one client. A connection to the internet has 2^64 addresses of IPv6, and can use all of them.
    public static String clientOf(String address) {
        return parseAddress(address.replaceFirst("%.*", ""))
                .map(parsed -> bitsOf(parsed) == IPV4_BITS
                        ? format(parsed)
                        : new NetworkRange(withoutHostBits(parsed, IPV6_CLIENT_BITS), IPV6_CLIENT_BITS).toString())
                .orElse(address);
    }

    public boolean contains(InetAddress address) {
        return bitsOf(address) == bitsOf(firstAddress)
                && withoutHostBits(address, prefixLength).equals(firstAddress);
    }

    public boolean overlaps(NetworkRange other) {
        return contains(other.firstAddress) || other.contains(firstAddress);
    }

    @Override
    public String toString() {
        return format(firstAddress) + "/" + prefixLength;
    }

    // Writes an IPv6 address in its short form, where "::" stands for the longest run of zeros.
    private static String format(InetAddress address) {
        String text = address.getHostAddress();
        return ZEROS.matcher(text)
                .results()
                .max(Comparator.comparingInt(run -> run.group().split(":").length))
                .map(run -> text.substring(0, run.start()) + "::" + text.substring(run.end()))
                .orElse(text);
    }

    private static int parseLength(String text, String address, InetAddress first) {
        int length = PREFIX_LENGTH.matcher(text).matches() ? Integer.parseInt(text) : -1;
        // The length of an IPv4 range that is written as IPv6 counts the 96 bits in front of it.
        boolean isMapped = address.contains(":") && bitsOf(first) == IPV4_BITS;
        int prefix = isMapped ? length - (IPV6_BITS - IPV4_BITS) : length;
        if (prefix < 0 || prefix > bitsOf(first)) {
            throw new IllegalArgumentException("/" + text + " is not a valid length for " + address);
        }
        return prefix;
    }

    private static int bitsOf(InetAddress address) {
        return address.getAddress().length * Byte.SIZE;
    }

    private static InetAddress withoutHostBits(InetAddress address, int prefixLength) {
        int size = address.getAddress().length;
        int hostBits = size * Byte.SIZE - prefixLength;
        byte[] bits = new BigInteger(1, address.getAddress())
                .shiftRight(hostBits)
                .shiftLeft(hostBits)
                .toByteArray();
        byte[] bytes = new byte[size];
        // The number can have fewer bytes than the address, or one more for its sign.
        int length = Math.min(bits.length, size);
        System.arraycopy(bits, bits.length - length, bytes, size - length, length);
        try {
            return InetAddress.getByAddress(bytes);
        } catch (UnknownHostException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
