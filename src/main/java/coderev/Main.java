package coderev;

/**
 * Entry point: starts the REST API (and the built React app, if present).
 *   mvn compile exec:java                          serves on port 8080
 *   mvn compile exec:java -Dexec.args="--port 9000"
 */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) throws Exception {
        coderev.web.WebServer.main(args);
    }
}
