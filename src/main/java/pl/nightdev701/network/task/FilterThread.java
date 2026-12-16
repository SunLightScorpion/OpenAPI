package pl.nightdev701.network.task;

/*

Lukas - 14:27
02.06.2024
https://github.com/NightDev701

© SunLightScorpion 2020 - 2024

*/

import pl.nightdev701.logger.AbstractLogger;

import java.io.*;
import java.net.*;
import java.util.List;
import java.util.logging.Level;

public class FilterThread implements Runnable {

    Socket client;
    List<String> blockedSite;
    AbstractLogger logger;

    public FilterThread(Socket client, List<String> blockedSite, AbstractLogger logger) {
        this.client = client;
        this.blockedSite = blockedSite;
        this.logger = logger;
    }

    private void sendForbidden(DataOutputStream outToClient) {
        try {
            outToClient.writeBytes("HTTP/1.1 403 Forbidden\r\n");
            outToClient.writeBytes("Content-Type: text/html\r\n");
            outToClient.writeBytes("\r\n");
            outToClient.writeBytes("<html><body><h1>403 Forbidden</h1><p>Access is blocked.</p></body></html>");
            outToClient.flush();
        } catch (IOException ex) {
            logger.log(Level.WARNING, ex.getMessage());
        }
    }

    private boolean isValidConnectTarget(String hostPort) {
        if (hostPort == null || hostPort.isBlank()) {
            return false;
        }
        int separator = hostPort.lastIndexOf(':');
        if (separator <= 0 || separator == hostPort.length() - 1) {
            return false;
        }
        String host = hostPort.substring(0, separator);
        String portText = hostPort.substring(separator + 1);
        try {
            int port = Integer.parseInt(portText);
            return (port == 443 || port == 8443) && !host.isBlank();
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private boolean isBlockedHost(String host) {
        if (host == null || blockedSite == null) {
            return host == null;
        }
        String normalizedHost = host.toLowerCase(java.util.Locale.ROOT).replaceFirst("\\.$", "");
        for (String blocked : blockedSite) {
            if (blocked != null
                    && normalizedHost.equals(blocked.toLowerCase(java.util.Locale.ROOT).replaceFirst("\\.$", ""))) {
                return true;
            }
        }
        return false;
    }

    private boolean isPublicDestination(String host) {
        return resolvePublicAddress(host) != null;
    }

    private boolean isAllowedHttpPort(String protocol, int port) {
        if ("http".equalsIgnoreCase(protocol)) {
            return port == 80 || port == 8080;
        }
        if ("https".equalsIgnoreCase(protocol)) {
            return port == 443 || port == 8443;
        }
        return false;
    }

    private InetAddress resolvePublicAddress(String host) {
        if (host == null || host.isBlank()) {
            return null;
        }
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress address : addresses) {
                if (address.isAnyLocalAddress()
                        || address.isLoopbackAddress()
                        || address.isLinkLocalAddress()
                        || address.isSiteLocalAddress()
                        || address.isMulticastAddress()
                        || isReservedIpv4Address(address)
                        || isReservedIpv6Address(address)) {
                    return null;
                }
            }
            return addresses.length == 0 ? null : addresses[0];
        } catch (UnknownHostException ex) {
            return null;
        }
    }

    private boolean isReservedIpv4Address(InetAddress address) {
        if (!(address instanceof Inet4Address)) {
            return false;
        }
        byte[] bytes = address.getAddress();
        int b0 = bytes[0] & 0xff;
        int b1 = bytes[1] & 0xff;
        if (b0 == 0 || b0 == 10 || b0 == 127) {
            return true;
        }
        if (b0 == 100 && b1 >= 64 && b1 <= 127) {
            return true;
        }
        if (b0 == 169 && b1 == 254) {
            return true;
        }
        if (b0 == 172 && b1 >= 16 && b1 <= 31) {
            return true;
        }
        if (b0 == 192 && (b1 == 0 || b1 == 168)) {
            return true;
        }
        if (b0 == 198 && (b1 == 18 || b1 == 19)) {
            return true;
        }
        if (b0 == 224) {
            return true;
        }
        return b0 >= 240;
    }

    private boolean isReservedIpv6Address(InetAddress address) throws UnknownHostException {
        if (!(address instanceof Inet6Address)) {
            return false;
        }
        byte[] bytes = address.getAddress();
        int first = bytes[0] & 0xff;
        if ((first & 0xfe) == 0xfc) {
            return true;
        }
        if ((first & 0xff) == 0xff) {
            return true;
        }
        boolean ipv4Mapped = true;
        for (int i = 0; i < 10; i++) {
            if (bytes[i] != 0) {
                ipv4Mapped = false;
                break;
            }
        }
        if (ipv4Mapped && (bytes[10] & 0xff) == 0xff && (bytes[11] & 0xff) == 0xff) {
            byte[] mapped = new byte[]{bytes[12], bytes[13], bytes[14], bytes[15]};
            return isReservedIpv4Address(InetAddress.getByAddress(mapped));
        }
        return false;
    }

    @Override
    public void run() {
        try {
            InputStream clientInput = client.getInputStream();
            OutputStream clientOutput = client.getOutputStream();

            BufferedReader inFromClient = new BufferedReader(new InputStreamReader(clientInput));
            DataOutputStream outToClient = new DataOutputStream(clientOutput);

            String requestLine = inFromClient.readLine();
            logger.log(Level.INFO, "Request Line: " + requestLine);

            if (requestLine != null) {
                String[] parts = requestLine.split(" ");
                if (parts.length == 3) {
                    String method = parts[0];
                    String url = parts[1];
                    String version = parts[2];

                    String host;
                    int port;
                    if ("CONNECT".equalsIgnoreCase(method)) {
                        if (!isValidConnectTarget(url)) {
                            sendForbidden(outToClient);
                            client.close();
                            return;
                        }
                        int separator = url.lastIndexOf(':');
                        host = url.substring(0, separator);
                        port = Integer.parseInt(url.substring(separator + 1));
                    } else {
                        URL targetURL = new URL(url);
                        if (!"http".equalsIgnoreCase(targetURL.getProtocol()) && !"https".equalsIgnoreCase(targetURL.getProtocol())) {
                            sendForbidden(outToClient);
                            client.close();
                            return;
                        }
                        host = targetURL.getHost();
                        port = targetURL.getPort() == -1
                                ? ("https".equalsIgnoreCase(targetURL.getProtocol()) ? 443 : 80)
                                : targetURL.getPort();
                        if (!isAllowedHttpPort(targetURL.getProtocol(), port)) {
                            sendForbidden(outToClient);
                            client.close();
                            return;
                        }
                    }

                    if (isBlockedHost(host)) {
                        sendForbidden(outToClient);
                    } else if (!isPublicDestination(host)) {
                        sendForbidden(outToClient);
                    } else {
                        if ("CONNECT".equalsIgnoreCase(method)) {
                            handleHttpsRequest(host, port, clientInput, clientOutput);
                        } else {
                            handleHttpRequest(parts, inFromClient, outToClient);
                        }
                    }
                }
            }
            client.close();
        } catch (Exception ex) {
            logger.log(Level.WARNING, ex.getMessage());
            ex.printStackTrace();
        }
    }

    private void handleHttpRequest(String[] parts, BufferedReader inFromClient, DataOutputStream outToClient) {
        try {
            String method = parts[0];
            String urlString = parts[1];
            String version = parts[2];

            URL url = new URL(urlString);
            String host = url.getHost();
            int port = url.getPort() == -1
                    ? ("https".equalsIgnoreCase(url.getProtocol()) ? 443 : 80)
                    : url.getPort();

            InetAddress targetAddress = resolvePublicAddress(host);
            if (targetAddress == null) {
                sendForbidden(outToClient);
                return;
            }
            Socket targetSocket = new Socket(targetAddress, port);
            OutputStream targetOutput = targetSocket.getOutputStream();
            InputStream targetInput = targetSocket.getInputStream();

            DataOutputStream outToTarget = new DataOutputStream(targetOutput);
            outToTarget.writeBytes(method + " " + url.getFile() + " " + version + "\r\n");

            String headerLine;
            while (!(headerLine = inFromClient.readLine()).isEmpty()) {
                outToTarget.writeBytes(headerLine + "\r\n");
            }
            outToTarget.writeBytes("\r\n");

            BufferedReader inFromTarget = new BufferedReader(new InputStreamReader(targetInput));
            String responseLine;
            while ((responseLine = inFromTarget.readLine()) != null) {
                outToClient.writeBytes(responseLine + "\r\n");
            }

            targetSocket.close();
        } catch (IOException ex) {
            logger.log(Level.WARNING, ex.getMessage());
            ex.printStackTrace();
        }
    }

    private void handleHttpsRequest(String host, int port, InputStream clientInput, OutputStream clientOutput) {
        try {
            InetAddress targetAddress = resolvePublicAddress(host);
            if (targetAddress == null) {
                sendForbidden(new DataOutputStream(clientOutput));
                return;
            }
            Socket targetSocket = new Socket(targetAddress, port);

            DataOutputStream outToClient = new DataOutputStream(clientOutput);
            outToClient.writeBytes("HTTP/1.1 200 Connection Established\r\n");
            outToClient.writeBytes("Proxy-Agent: JavaProxy/1.0\r\n");
            outToClient.writeBytes("\r\n");
            outToClient.flush();

            InputStream targetInput = targetSocket.getInputStream();
            OutputStream targetOutput = targetSocket.getOutputStream();

            Thread clientToServer = new Thread(() -> {
                try {
                    byte[] buffer = new byte[4096];
                    int read;
                    while ((read = clientInput.read(buffer)) != -1) {
                        targetOutput.write(buffer, 0, read);
                        targetOutput.flush();
                    }
                } catch (IOException ex) {
                    logger.log(Level.WARNING, ex.getMessage());
                    ex.printStackTrace();
                }
            });

            Thread serverToClient = new Thread(() -> {
                try {
                    byte[] buffer = new byte[4096];
                    int read;
                    while ((read = targetInput.read(buffer)) != -1) {
                        clientOutput.write(buffer, 0, read);
                        clientOutput.flush();
                    }
                } catch (IOException ex) {
                    logger.log(Level.WARNING, ex.getMessage());
                    ex.printStackTrace();
                }
            });

            clientToServer.start();
            serverToClient.start();

            clientToServer.join();
            serverToClient.join();

            targetSocket.close();
        } catch (IOException | InterruptedException ex) {
            logger.log(Level.WARNING, ex.getMessage());
            ex.printStackTrace();
        }
    }

}
