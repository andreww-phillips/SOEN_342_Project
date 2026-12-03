import java.sql.*;
import java.util.*;

public class UserRepository {
    private final Database database;

    public UserRepository(Database database) {
        this.database = database;
    }

    public Map<String, User> loadAll() throws SQLException {
        Map<String, User> users = new LinkedHashMap<>();
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement("SELECT user_id FROM app_user ORDER BY rowid");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                User user = new User(rows.getString("user_id"));
                users.put(user.getUserId(), user);
            }
        }
        return users;
    }

    public void save(User user) throws SQLException {
        try (Connection connection = database.connect(); PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO app_user (user_id) VALUES (?)")) {
            statement.setString(1, user.getUserId());
            statement.executeUpdate();
        }
    }
}
