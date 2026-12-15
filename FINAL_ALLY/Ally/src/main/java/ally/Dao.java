package ally;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class Dao<T extends Models.Entity> {

    @FunctionalInterface
    public interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private String table;
    private RowMapper<T> mapper;

    public Dao(String table, RowMapper<T> mapper) {
        this.table = table;
        this.mapper = mapper;
    }

    public List<T> findAll() throws SQLException {
        List<T> list = new ArrayList<>();

        try (Connection con = Database.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM " + table)) {

            while (rs.next()) {
                list.add(mapper.map(rs));
            }
        }
        return list;
    }

    public List<T> find(String condition, Object... params) throws SQLException {
        List<T> list = new ArrayList<>();
        String sql = "SELECT * FROM " + table + " " + condition;

        try (Connection con = Database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            Database.bind(ps, params);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapper.map(rs));
                }
            }
        }
        return list;
    }

    public T findById(long id) throws SQLException {
        List<T> found = find("WHERE id = ?", id);
        if (found.isEmpty()) {
            throw new NotFoundException("Record " + id + " not found");
        }
        return found.get(0);
    }
}
