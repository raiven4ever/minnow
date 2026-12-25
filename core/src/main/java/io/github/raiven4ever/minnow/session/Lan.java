package io.github.raiven4ever.minnow.session;

import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Lan {
    static final int PORT = 47591;
    private static final int TIMEOUT = 1800;
    private static final String PROBE = "Minnow/1?";
    private Lan() {}

    static List<InterfaceAddress> interfaces() throws SocketException {
        List<InterfaceAddress> result = new ArrayList<>();
        for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!network.isUp() || network.isLoopback()) continue;
            for (InterfaceAddress link : network.getInterfaceAddresses()) {
                if (link.getBroadcast() != null && link.getAddress().isSiteLocalAddress()) result.add(link);
            }
        }
        return result;
    }

    static boolean local(InetAddress address) throws SocketException {
        if (address.isLoopbackAddress()) return true;
        if (!address.isSiteLocalAddress() || !(address instanceof Inet4Address)) return false;
        for (InterfaceAddress link : interfaces()) {
            int mask = -1 << (32 - link.getNetworkPrefixLength());
            if ((number(address) & mask) == (number(link.getAddress()) & mask)) return true;
        }
        return false;
    }

    private static int number(InetAddress address) {
        return java.nio.ByteBuffer.wrap(address.getAddress()).getInt();
    }

    static InetAddress parse(String ip) throws IOException {
        if (!ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) throw new IOException("Invalid address");
        InetAddress address = InetAddress.getByName(ip);
        if (!local(address)) throw new IOException("Not on this network");
        return address;
    }

    private static DatagramPacket packet(String message, InetAddress address, int port) {
        byte[] data = message.getBytes(StandardCharsets.US_ASCII);
        return new DatagramPacket(data, data.length, address, port);
    }

    static InetAddress discover(String expected) throws IOException {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setBroadcast(true);
            socket.send(packet(PROBE, InetAddress.getByName("255.255.255.255"), PORT));
            for (InterfaceAddress link : interfaces())
                socket.send(packet(PROBE, link.getBroadcast(), PORT));
            long until = Platform.millis() + TIMEOUT;
            DatagramPacket response = new DatagramPacket(new byte[128], 128);
            while (Platform.millis() < until) {
                socket.setSoTimeout((int) Math.max(1, until - Platform.millis()));
                response.setLength(128);
                socket.receive(response);
                String text = message(response);
                if (local(response.getAddress()) && text.startsWith("Minnow/1 " + expected))
                    return response.getAddress();
            }
            throw new SocketTimeoutException();
        }
    }

    static void answer(DatagramSocket socket, java.util.function.Supplier<String> status) throws IOException {
        DatagramPacket request = new DatagramPacket(new byte[64], 64);
        socket.receive(request);
        String identity = status.get();
        if (identity != null && PROBE.equals(message(request)) && local(request.getAddress()))
            socket.send(packet("Minnow/1 " + identity, request.getAddress(), request.getPort()));
    }

    private static String message(DatagramPacket packet) {
        return new String(packet.getData(), 0, packet.getLength(), StandardCharsets.US_ASCII);
    }
}
