package io.hybrick.tunnel.config;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A running cloudflared quick tunnel process.
 *
 * <p>Starts a {@code cloudflared tunnel --url &lt;hostUrl&gt;} process, parses the public
 * URL from its standard output, and keeps the process alive until {@link #stop()} is called.
 */
public interface CloudflaredTunnel {

    /**
     * Starts the cloudflared process and waits for the public URL to appear.
     *
     * @param hostUrl the URL to tunnel (e.g. {@code http://127.0.0.1:3000})
     * @return the public URL assigned by Cloudflare (e.g. {@code https://abc.trycloudflare.com})
     * @throws IOException if the process cannot be started or the URL cannot be parsed
     * @throws InterruptedException if the thread is interrupted while waiting
     */
    String start(String hostUrl) throws IOException, InterruptedException;

    /**
     * Returns the public URL assigned by Cloudflare, or {@code null} if not yet available.
     */
    String getPublicUrl();

    /**
     * Stops the cloudflared process.
     */
    void stop();

    /**
     * Whether the process is still running.
     */
    boolean isRunning();

    /**
     * Returns the process ID, or {@code null} if not started.
     */
    Long getProcessId();
}

/**
 * Default implementation of {@link CloudflaredTunnel} using {@link ProcessBuilder}.
 *
 * <p>cloudflared is invoked with a fixed argument vector:
 * {@code cloudflared tunnel --url &lt;hostUrl&gt;}. The public URL is parsed from stdout
 * using a regex that matches {@code https://<name>.trycloudflare.com}.
 */
class DefaultCloudflaredTunnel implements CloudflaredTunnel {

    private static final Pattern URL_PATTERN = Pattern.compile(
            "https://[a-zA-Z0-9-]+\\.trycloudflare\\.com");

    private final String binary;
    private Process process;
    private String publicUrl;
    private Long processId;
    private Thread readerThread;

    /**
     * Creates the tunnel process wrapper.
     *
     * @param binary path to the cloudflared executable
     */
    DefaultCloudflaredTunnel(String binary) {
        this.binary = binary;
    }

    @Override
    public String start(String hostUrl) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(binary, "tunnel", "--url", hostUrl);
        pb.redirectErrorStream(true);
        process = pb.start();
        processId = process.pid();

        readerThread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    Matcher m = URL_PATTERN.matcher(line);
                    if (m.find()) {
                        publicUrl = m.group();
                        break;
                    }
                }
            } catch (IOException e) {
                // Process may have been closed; ignore
            }
        });
        readerThread.setDaemon(true);
        readerThread.start();

        // Wait up to 30 seconds for the URL to appear
        long deadline = System.currentTimeMillis() + 30_000;
        while (publicUrl == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
            if (!process.isAlive()) {
                break;
            }
        }

        if (publicUrl == null) {
            stop();
            throw new IOException("cloudflared did not return a public URL");
        }
        return publicUrl;
    }

    @Override
    public void stop() {
        if (readerThread != null) {
            readerThread.interrupt();
        }
        if (process != null && process.isAlive()) {
            process.destroyForcibly();
            try {
                process.waitFor();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public boolean isRunning() {
        return process != null && process.isAlive();
    }

    @Override
    public Long getProcessId() {
        return processId;
    }

    @Override
    public String getPublicUrl() {
        return publicUrl;
    }

    List<String> getOutputLines() {
        return new ArrayList<>();
    }
}
