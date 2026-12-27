package com.cooltrickshome;

import java.awt.GraphicsEnvironment;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import javax.swing.JOptionPane;

/** Keep this entry point compatible with Windows file associations that still use Java 8. */
public final class Launcher {
    private static final boolean WINDOWS = File.separatorChar == '\\';

    public static void main(String[] args) {
        boolean check = args.length == 1 && "--check".equals(args[0]);
        try {
            File location = new File(Launcher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (!supported(System.getProperty("java.specification.version"))
                    || !tool(new File(System.getProperty("java.home"), "bin"), "javac").isFile()) {
                if (location.isFile() && !Boolean.getBoolean("apkrepatcher.relaunched")) {
                    relaunch(location, args, check);
                    return;
                }
                throw new IOException("APKRepatcher requires JDK 17 or newer. Set JAVA_HOME or add its bin directory to PATH.");
            }
            File base = location.isFile() ? location.getParentFile() : new File("").getAbsoluteFile();
            if (location.isFile() && LibrarySet.route(location, args, check)) return;
            checkLibraries(base, check);
            if (check) {
                System.out.println("OK - APKRepatcher, JDK " + System.getProperty("java.version") + ", " + base);
                return;
            }
            APKRepatcher.main(args);
        } catch (Exception | LinkageError error) {
            error.printStackTrace();
            if (!check && !GraphicsEnvironment.isHeadless()) {
                JOptionPane.showMessageDialog(null, error.toString(), "APKRepatcher", JOptionPane.ERROR_MESSAGE);
            }
            System.exit(1);
        }
    }

    private static File tool(File bin, String name) {
        return new File(bin, WINDOWS ? name + ".exe" : name);
    }

    private static boolean supported(String version) {
        if (version == null) return false;
        String major = version.replace("\"", "").split("[.\\-+]")[0];
        return major.matches("[0-9]{1,3}") && Integer.parseInt(major) >= 17;
    }

    private static void relaunch(File jar, String[] args, boolean check) throws Exception {
        Set<File> bins = new LinkedHashSet<>();
        String home = System.getenv("JAVA_HOME");
        if (home != null) bins.add(new File(home, "bin"));
        String path = System.getenv("PATH");
        if (path != null) {
            for (String dir : path.split(Pattern.quote(File.pathSeparator))) {
                bins.add(new File(dir.replace("\"", "")));
            }
        }
        for (File bin : bins) {
            if (!bin.isAbsolute() || !tool(bin, "javac").isFile()) continue;
            Properties release = new Properties();
            try (InputStream input = Files.newInputStream(new File(bin.getParentFile(), "release").toPath())) {
                release.load(input);
            } catch (IOException ignored) {
                continue;
            }
            if (!supported(release.getProperty("JAVA_VERSION"))) continue;
            File java = tool(bin, WINDOWS && !check ? "javaw" : "java");
            if (!java.isFile()) continue;
            List<String> command = new ArrayList<>(Arrays.asList(java.getAbsolutePath(),
                    "-Dapkrepatcher.relaunched=true", "-jar", jar.getAbsolutePath()));
            command.addAll(Arrays.asList(args));
            ProcessBuilder builder = new ProcessBuilder(command).directory(jar.getParentFile());
            if (check) System.exit(builder.inheritIO().start().waitFor());
            builder.inheritIO().start();
            return;
        }
        throw new IOException("Cannot find JDK 17 or newer. Set JAVA_HOME or add its bin directory to PATH.");
    }

    private static void checkLibraries(File base, boolean verify) throws Exception {
        Properties files = new Properties();
        try (InputStream in = Launcher.class.getResourceAsStream("/libraries.properties")) {
            if (in != null) {
                files.load(in);
            } else if (verify) {
                throw new IOException("No library index in this JAR. Use the complete distribution from build.py.");
            }
        }
        List<String> issues = new ArrayList<>();
        for (String name : files.stringPropertyNames()) {
            File file = new File(base, "APKRepatcher_lib/" + name);
            if (!file.isFile() || (verify && !files.getProperty(name).equals(sha256(file)))) {
                issues.add(name);
            }
        }
        if (!issues.isEmpty()) {
            throw new IOException("Missing or damaged files in APKRepatcher_lib:\n" + String.join("\n", issues));
        }
        for (String name : Arrays.asList("org.fife.ui.rsyntaxtextarea.RSyntaxTextArea",
                "org.apache.commons.io.FileUtils", "net.lingala.zip4j.ZipFile",
                "com.formdev.flatlaf.FlatDarkLaf", "com.google.gson.JsonParser")) {
            Class<?> type = Class.forName(name, false, Launcher.class.getClassLoader());
            if (System.getProperty(LibrarySet.ACTIVE) != null) {
                File source = new File(type.getProtectionDomain().getCodeSource().getLocation().toURI());
                if (!source.toPath().startsWith(LibrarySet.root(base.toPath()))) {
                    throw new IOException("Update is missing " + name);
                }
            }
        }
    }

    private static String sha256(File file) throws Exception {
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file.toPath())) {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) hex.append(String.format("%02x", b));
        return hex.toString();
    }
}
