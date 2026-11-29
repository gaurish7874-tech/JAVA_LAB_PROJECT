package coderev;

import coderev.ui.CodeRevApp;

/**
 * Entry point.
 *   java coderev.Main            launches the JavaFX interface
 *   java coderev.Main --console  launches the text-mode interface
 *   java coderev.Main --web      starts the REST API (and the built React app) on port 8080
 */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) throws Exception {
        for (String arg : args) {
            if ("--web".equals(arg)) {
                coderev.web.WebServer.main(args);
                return;
            }
            if ("--console".equals(arg)) {
                coderev.console.ConsoleApp.main(args);
                return;
            }
        }
        CodeRevApp.launch(CodeRevApp.class, args);
    }
}
