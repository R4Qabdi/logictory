package com.logictory.auth;

import com.logictory.game.Circuit;
import com.logictory.game.CircuitState;
import com.logictory.game.Gate;
import com.logictory.game.GateType;
import com.logictory.schematic.SchematicCodec;
import org.mindrot.jbcrypt.BCrypt;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * MySQL connection settings, schema setup and first-run sample data.
 *
 * <p>Connection details can be overridden with the {@code LOGICTORY_DB_URL},
 * {@code LOGICTORY_DB_USER} and {@code LOGICTORY_DB_PASSWORD} environment variables.
 * The default URL targets a local server, creates the database on first use and uses
 * short timeouts so an absent server is detected quickly and the app falls back to
 * guest mode.</p>
 */
public final class DatabaseConfig {
    private static final String DEFAULT_URL = System.getenv().getOrDefault(
            "LOGICTORY_DB_URL",
            "jdbc:mysql://localhost:3306/logictory"
                    + "?createDatabaseIfNotExist=true"
                    + "&useSSL=false"
                    + "&allowPublicKeyRetrieval=true"
                    + "&connectTimeout=3000"
                    + "&socketTimeout=10000"
    );
    private static final String DEFAULT_USER = System.getenv().getOrDefault("LOGICTORY_DB_USER", "root");
    private static final String DEFAULT_PASSWORD = System.getenv().getOrDefault("LOGICTORY_DB_PASSWORD", "");

    /** Account that owns the bundled example schematics. */
    private static final String SEED_AUTHOR = "logictory_team";
    /** BCrypt cost for the seed author's throwaway password; it is never checked. */
    private static final int SEED_PASSWORD_LOG_ROUNDS = 10;

    private static final String CREATE_USERS_TABLE = """
            CREATE TABLE IF NOT EXISTS users (
                id INT AUTO_INCREMENT PRIMARY KEY,
                username VARCHAR(50) NOT NULL UNIQUE,
                password_hash VARCHAR(255) NOT NULL,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """;
    /**
     * Saved and published schematics share one table; {@code is_public} tells them apart.
     * {@code data_json} holds {@link SchematicCodec} text despite its historical name.
     */
    private static final String CREATE_SCHEMATICS_TABLE = """
            CREATE TABLE IF NOT EXISTS schematics (
                id INT AUTO_INCREMENT PRIMARY KEY,
                user_id INT NOT NULL,
                name VARCHAR(100) NOT NULL,
                data_json TEXT NOT NULL,
                is_public BOOLEAN NOT NULL DEFAULT FALSE,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
            )
            """;
    private static final String CREATE_ONLINE_LEVELS_TABLE = """
            CREATE TABLE IF NOT EXISTS online_levels (
                id INT AUTO_INCREMENT PRIMARY KEY,
                author_id INT NOT NULL,
                name VARCHAR(100) NOT NULL,
                level_json TEXT NOT NULL,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY (author_id) REFERENCES users(id) ON DELETE CASCADE
            )
            """;

    private static final String SELECT_USER_ID_SQL = "SELECT id FROM users WHERE username = ?";
    private static final String INSERT_USER_SQL = "INSERT INTO users (username, password_hash) VALUES (?, ?)";
    private static final String COUNT_PUBLIC_SCHEMATICS_SQL =
            "SELECT COUNT(*) FROM schematics WHERE user_id = ? AND is_public = TRUE";
    private static final String INSERT_PUBLIC_SCHEMATIC_SQL =
            "INSERT INTO schematics (user_id, name, data_json, is_public) VALUES (?, ?, ?, TRUE)";

    private DatabaseConfig() {
    }

    /** Opens a new connection; callers are responsible for closing it. */
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DEFAULT_URL, DEFAULT_USER, DEFAULT_PASSWORD);
    }

    /**
     * Creates any missing tables, upgrades older schemas and seeds example content.
     * Safe to call on every start-up.
     *
     * @throws SQLException if the database is unreachable or the schema cannot be created
     */
    public static void initializeSchema() throws SQLException {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute(CREATE_USERS_TABLE);
            stmt.execute(CREATE_SCHEMATICS_TABLE);
            ensureSchematicsPublicColumn(conn);
            stmt.execute(CREATE_ONLINE_LEVELS_TABLE);

            try {
                seedOnlineSamples(conn);
            } catch (SQLException | RuntimeException e) {
                // Sample content is optional: never prevent the app from starting.
                System.err.println("Warning: Could not seed example online schematics (" + e.getMessage() + ").");
            }
        }
    }

    /**
     * Migration for databases created before publishing existed: {@code CREATE TABLE IF
     * NOT EXISTS} leaves an old {@code schematics} table untouched, so add the column here.
     */
    private static void ensureSchematicsPublicColumn(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SHOW COLUMNS FROM schematics LIKE 'is_public'")) {
            if (!rs.next()) {
                stmt.execute("ALTER TABLE schematics ADD COLUMN is_public BOOLEAN NOT NULL DEFAULT FALSE");
            }
        }
    }

    // ---------------------------------------------------------------- sample content

    /**
     * Adds a small set of example circuits to the Online tab the first time the
     * database is created. Re-running is harmless: the samples are skipped once
     * the seed author owns at least one online schematic.
     */
    private static void seedOnlineSamples(Connection conn) throws SQLException {
        int authorId = ensureSeedAuthor(conn);
        if (hasPublicSchematics(conn, authorId)) {
            return;
        }

        List<SeedSchematic> samples = List.of(
                new SeedSchematic("Half Adder", halfAdder()),
                new SeedSchematic("Full Adder", fullAdder()),
                new SeedSchematic("2-to-1 Multiplexer", multiplexer()),
                new SeedSchematic("SR Latch", srLatch()),
                new SeedSchematic("NAND-only XOR", nandXor()));

        try (PreparedStatement insert = conn.prepareStatement(INSERT_PUBLIC_SCHEMATIC_SQL)) {
            for (SeedSchematic sample : samples) {
                insert.setInt(1, authorId);
                insert.setString(2, sample.name());
                insert.setString(3, SchematicCodec.encode(sample.circuit()));
                insert.executeUpdate();
            }
        }
    }

    private static boolean hasPublicSchematics(Connection conn, int userId) throws SQLException {
        try (PreparedStatement count = conn.prepareStatement(COUNT_PUBLIC_SCHEMATICS_SQL)) {
            count.setInt(1, userId);
            try (ResultSet rs = count.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    /**
     * Returns the id of the seed author, creating the account if needed. The account
     * gets a random password hash so nobody can sign in as it.
     */
    private static int ensureSeedAuthor(Connection conn) throws SQLException {
        OptionalInt existing = findUserId(conn, SEED_AUTHOR);
        if (existing.isPresent()) {
            return existing.getAsInt();
        }

        String unusablePassword = BCrypt.hashpw(UUID.randomUUID().toString(),
                BCrypt.gensalt(SEED_PASSWORD_LOG_ROUNDS));
        try (PreparedStatement insert = conn.prepareStatement(INSERT_USER_SQL, Statement.RETURN_GENERATED_KEYS)) {
            insert.setString(1, SEED_AUTHOR);
            insert.setString(2, unusablePassword);
            insert.executeUpdate();
            try (ResultSet keys = insert.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
        }

        // Another process may have created the account between the SELECT and INSERT.
        return findUserId(conn, SEED_AUTHOR)
                .orElseThrow(() -> new SQLException("Could not create the seed author account."));
    }

    private static OptionalInt findUserId(Connection conn, String username) throws SQLException {
        try (PreparedStatement select = conn.prepareStatement(SELECT_USER_ID_SQL)) {
            select.setString(1, username);
            try (ResultSet rs = select.executeQuery()) {
                return rs.next() ? OptionalInt.of(rs.getInt("id")) : OptionalInt.empty();
            }
        }
    }

    // Example circuits. Coordinates are board pixels chosen to give a tidy left-to-right
    // layout; wire() arguments are (source, target, target input port).

    /** Sum = A XOR B, Carry = A AND B. */
    private static CircuitState halfAdder() {
        Circuit circuit = new Circuit();
        Gate a = circuit.addGate(GateType.INPUT, 60, 80);
        Gate b = circuit.addGate(GateType.INPUT, 60, 220);
        Gate xor = circuit.addGate(GateType.XOR, 300, 80);
        Gate and = circuit.addGate(GateType.AND, 300, 220);
        Gate sum = circuit.addGate(GateType.OUTPUT, 540, 80);
        Gate carry = circuit.addGate(GateType.OUTPUT, 540, 220);

        wire(circuit, a, xor, 0);
        wire(circuit, b, xor, 1);
        wire(circuit, a, and, 0);
        wire(circuit, b, and, 1);
        wire(circuit, xor, sum, 0);
        wire(circuit, and, carry, 0);
        return circuit.snapshot();
    }

    /** Two half adders plus an OR for the carry. */
    private static CircuitState fullAdder() {
        Circuit circuit = new Circuit();
        Gate a = circuit.addGate(GateType.INPUT, 40, 40);
        Gate b = circuit.addGate(GateType.INPUT, 40, 160);
        Gate carryIn = circuit.addGate(GateType.INPUT, 40, 280);
        Gate xor1 = circuit.addGate(GateType.XOR, 230, 40);
        Gate xor2 = circuit.addGate(GateType.XOR, 420, 160);
        Gate and1 = circuit.addGate(GateType.AND, 420, 40);
        Gate and2 = circuit.addGate(GateType.AND, 420, 280);
        Gate or = circuit.addGate(GateType.OR, 610, 160);
        Gate sum = circuit.addGate(GateType.OUTPUT, 800, 160);
        Gate carryOut = circuit.addGate(GateType.OUTPUT, 800, 40);

        wire(circuit, a, xor1, 0);
        wire(circuit, b, xor1, 1);
        wire(circuit, xor1, xor2, 0);
        wire(circuit, carryIn, xor2, 1);
        wire(circuit, a, and1, 0);
        wire(circuit, b, and1, 1);
        wire(circuit, xor1, and2, 0);
        wire(circuit, carryIn, and2, 1);
        wire(circuit, and1, or, 0);
        wire(circuit, and2, or, 1);
        wire(circuit, xor2, sum, 0);
        wire(circuit, or, carryOut, 0);
        return circuit.snapshot();
    }

    /** Out = select ? B : A. */
    private static CircuitState multiplexer() {
        Circuit circuit = new Circuit();
        Gate a = circuit.addGate(GateType.INPUT, 40, 60);
        Gate b = circuit.addGate(GateType.INPUT, 40, 200);
        Gate select = circuit.addGate(GateType.INPUT, 40, 340);
        Gate not = circuit.addGate(GateType.NOT, 230, 340);
        Gate andA = circuit.addGate(GateType.AND, 420, 60);
        Gate andB = circuit.addGate(GateType.AND, 420, 200);
        Gate or = circuit.addGate(GateType.OR, 610, 130);
        Gate out = circuit.addGate(GateType.OUTPUT, 800, 130);

        wire(circuit, select, not, 0);
        wire(circuit, a, andA, 0);
        wire(circuit, not, andA, 1);
        wire(circuit, b, andB, 0);
        wire(circuit, select, andB, 1);
        wire(circuit, andA, or, 0);
        wire(circuit, andB, or, 1);
        wire(circuit, or, out, 0);
        return circuit.snapshot();
    }

    /** Cross-coupled NOR latch; demonstrates feedback wiring. */
    private static CircuitState srLatch() {
        Circuit circuit = new Circuit();
        Gate set = circuit.addGate(GateType.INPUT, 40, 80);
        Gate reset = circuit.addGate(GateType.INPUT, 40, 300);
        Gate norSet = circuit.addGate(GateType.NOR, 280, 80);
        Gate norReset = circuit.addGate(GateType.NOR, 280, 300);
        Gate q = circuit.addGate(GateType.OUTPUT, 540, 80);
        Gate qNot = circuit.addGate(GateType.OUTPUT, 540, 300);

        wire(circuit, set, norSet, 0);
        wire(circuit, norReset, norSet, 1);
        wire(circuit, reset, norReset, 0);
        wire(circuit, norSet, norReset, 1);
        wire(circuit, norSet, q, 0);
        wire(circuit, norReset, qNot, 0);
        return circuit.snapshot();
    }

    /** The classic four-NAND XOR. */
    private static CircuitState nandXor() {
        Circuit circuit = new Circuit();
        Gate a = circuit.addGate(GateType.INPUT, 40, 80);
        Gate b = circuit.addGate(GateType.INPUT, 40, 240);
        Gate nand = circuit.addGate(GateType.NAND, 230, 160);
        Gate left = circuit.addGate(GateType.NAND, 420, 80);
        Gate right = circuit.addGate(GateType.NAND, 420, 240);
        Gate outputNand = circuit.addGate(GateType.NAND, 620, 160);
        Gate out = circuit.addGate(GateType.OUTPUT, 800, 160);

        wire(circuit, a, nand, 0);
        wire(circuit, b, nand, 1);
        wire(circuit, a, left, 0);
        wire(circuit, nand, left, 1);
        wire(circuit, b, right, 0);
        wire(circuit, nand, right, 1);
        wire(circuit, left, outputNand, 0);
        wire(circuit, right, outputNand, 1);
        wire(circuit, outputNand, out, 0);
        return circuit.snapshot();
    }

    private static void wire(Circuit circuit, Gate source, Gate target, int targetPort) {
        circuit.connect(source.id(), target.id(), targetPort);
    }

    private record SeedSchematic(String name, CircuitState circuit) {
    }
}
