package ally;

import java.io.InputStream;
import java.sql.*;
import java.util.Properties;

public class Database {

    @FunctionalInterface
    public interface TransactionWork {
        void run(Connection con) throws SQLException;
    }

    private static String url;
    private static String username;
    private static String password;

    static {
        try (InputStream in = Database.class.getClassLoader().getResourceAsStream("db.properties")) {
            Properties props = new Properties();
            props.load(in);
            url = props.getProperty("db.url");
            username = props.getProperty("db.username");
            password = props.getProperty("db.password");

            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (Exception e) {
            throw new RuntimeException("Could not read db.properties or load the MySQL driver", e);
        }
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, username, password);
    }

    public static void bind(PreparedStatement ps, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
    }

    public static int update(String sql, Object... params) throws SQLException {
        try (Connection con = getConnection()) {
            return update(con, sql, params);
        }
    }

    public static int update(Connection con, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        }
    }

    public static void updateExisting(String what, String sql, Object... params) throws SQLException {
        if (update(sql, params) == 0) {
            throw new NotFoundException(what + " not found");
        }
    }

    public static long insert(String sql, Object... params) throws SQLException {
        try (Connection con = getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, params);
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
            return -1;
        }
    }

    public static void inTransaction(TransactionWork work) throws SQLException {
        try (Connection con = getConnection()) {
            con.setAutoCommit(false);
            try {
                work.run(con);
                con.commit();
            } catch (SQLException | RuntimeException e) {
                con.rollback();
                throw e;
            }
        }
    }

    public static void ensureSchema() throws SQLException {
        try (Connection con = getConnection(); Statement st = con.createStatement()) {

            st.executeUpdate("CREATE TABLE IF NOT EXISTS users ("
                    + "id BIGINT PRIMARY KEY AUTO_INCREMENT, "
                    + "name VARCHAR(80) NOT NULL, "
                    + "email VARCHAR(120) NOT NULL UNIQUE, "
                    + "password_hash VARCHAR(255) NOT NULL, "
                    + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");

            st.executeUpdate("CREATE TABLE IF NOT EXISTS goal_contributions ("
                    + "id BIGINT PRIMARY KEY AUTO_INCREMENT, "
                    + "goal_id BIGINT NOT NULL, "
                    + "amount DECIMAL(12,2) NOT NULL, "
                    + "contributed_on DATE NOT NULL, "
                    + "FOREIGN KEY (goal_id) REFERENCES savings_goals(id) ON DELETE CASCADE)");

            st.executeUpdate("CREATE TABLE IF NOT EXISTS group_payments ("
                    + "id BIGINT PRIMARY KEY AUTO_INCREMENT, "
                    + "group_id BIGINT NOT NULL, "
                    + "from_member VARCHAR(100) NOT NULL, "
                    + "to_member VARCHAR(100) NOT NULL, "
                    + "amount DECIMAL(12,2) NOT NULL, "
                    + "paid_on DATE NOT NULL, "
                    + "FOREIGN KEY (group_id) REFERENCES groups_finance(id) ON DELETE CASCADE)");

            if (!hasColumn(con, "payment_reminders", "repeat_monthly")) {
                st.executeUpdate("ALTER TABLE payment_reminders ADD COLUMN repeat_monthly BOOLEAN DEFAULT FALSE");
                System.out.println("Upgraded payment_reminders: added repeat_monthly");
            }
        }
    }

    private static boolean hasColumn(Connection con, String table, String column) throws SQLException {
        DatabaseMetaData meta = con.getMetaData();
        try (ResultSet rs = meta.getColumns(con.getCatalog(), null, table, column)) {
            return rs.next();
        }
    }
}
