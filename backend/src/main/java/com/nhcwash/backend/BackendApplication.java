package com.nhcwash.backend;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import io.github.cdimascio.dotenv.Dotenv;

@SpringBootApplication
@EnableAsync
@EnableScheduling
public class BackendApplication {

	private static final Logger log = LoggerFactory.getLogger(BackendApplication.class);

	public static void main(String[] args) {
		loadDotEnv();
		SpringApplication.run(BackendApplication.class, args);
	}

	/**
	 * Loads a local {@code .env} (backend working directory) into JVM system properties BEFORE Spring
	 * starts, so the {@code ${MAIL_USERNAME}}/{@code ${MAIL_PASSWORD}}/… placeholders in
	 * application.properties resolve regardless of how the app is launched — IDE "Run" buttons
	 * (Cursor, IntelliJ, VS Code) do NOT inherit the shell's exported environment.
	 *
	 * <p>Defensive by design:
	 * <ul>
	 *   <li>if no {@code .env} file exists, this is a silent no-op ({@code ignoreIfMissing}) and the
	 *       app falls back to the real OS environment — production using real env vars keeps working;</li>
	 *   <li>a real OS environment variable (or an already-set system property) ALWAYS wins — a key
	 *       present in the environment is never overridden by the {@code .env} value;</li>
	 *   <li><b>blank</b> {@code .env} values are ignored, so an unfilled {@code KEY=} does NOT clobber
	 *       an {@code application.properties} default such as {@code ${DB_URL:jdbc:...}} (which would
	 *       otherwise resolve to an empty string and break the datasource).</li>
	 * </ul>
	 */
	/**
	 * Directories searched (in order) for the {@code .env}, relative to the process working directory.
	 * "backend" matches when the app is launched from the project ROOT (Cursor/IntelliJ default);
	 * "." matches when it is launched from the backend module itself (mvnw / spring-boot:run).
	 */
	private static final String[] ENV_DIR_CANDIDATES = { "backend", "." };

	private static void loadDotEnv() {
		var builder = Dotenv.configure().ignoreIfMissing();
		String dir = firstDirContainingEnv();
		if (dir != null) {
			builder = builder.directory(dir);
		}
		Dotenv dotenv = builder.load();
		dotenv.entries(Dotenv.Filter.DECLARED_IN_ENV_FILE).forEach(entry -> {
			String key = entry.getKey();
			String value = entry.getValue();
			if (value != null && !value.isBlank()
					&& System.getenv(key) == null && System.getProperty(key) == null) {
				System.setProperty(key, value);
			}
		});
		logMailEnvStatus(dir);
	}

	/** Returns the first candidate directory (relative to cwd) that actually contains a {@code .env}, or null. */
	private static String firstDirContainingEnv() {
		for (String dir : ENV_DIR_CANDIDATES) {
			if (new java.io.File(dir, ".env").isFile()) {
				return dir;
			}
		}
		return null;
	}

	/**
	 * One-line startup diagnostic so a filled-in {@code .env} can be confirmed from the logs.
	 * Prints the resolved MAIL_USERNAME and the MAIL_PASSWORD <em>length only</em> (never the value).
	 */
	private static void logMailEnvStatus(String loadedFromDir) {
		String user = effectiveValue("MAIL_USERNAME");
		String pass = effectiveValue("MAIL_PASSWORD");
		// Mirrors application.properties: nhcwash.mail.from=${MAIL_FROM:${MAIL_USERNAME:noreply@nhcwash.local}}.
		String from = effectiveValue("MAIL_FROM");
		if (from == null || from.isBlank()) {
			from = (user == null || user.isBlank()) ? "noreply@nhcwash.local" : user;
		}
		String source = loadedFromDir == null
				? "no .env found (using OS env only)"
				: new java.io.File(loadedFromDir, ".env").getAbsolutePath();
		log.info("Mail env at startup — MAIL_USERNAME={}, MAIL_PASSWORD length={}, From={} (source: {})",
				(user == null || user.isBlank()) ? "<EMPTY>" : user,
				pass == null ? 0 : pass.length(),
				from,
				source);
	}

	/** Effective value Spring will see for a placeholder: OS env var wins, else the .env-sourced system property. */
	private static String effectiveValue(String key) {
		String fromEnv = System.getenv(key);
		return fromEnv != null ? fromEnv : System.getProperty(key);
	}
}
