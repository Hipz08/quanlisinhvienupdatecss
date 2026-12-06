import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class StudentDAO{
    private static final String SELECT =
            "SELECT student_id, full_name, major, credit, type, paid FROM students";

    public List<Student> findAll(){
        List<Student> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SELECT + " ORDER BY student_id");
             ResultSet rs = ps.executeQuery()){
            while (rs.next())
                list.add(toStudent(rs));
            return list;
        } catch (SQLException e){
            throw error(e);
        }
    }

    public Student findById(String studentId){
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SELECT + " WHERE student_id = ?")){
            ps.setString(1, studentId);
            try (ResultSet rs = ps.executeQuery()){
                return rs.next() ? toStudent(rs) : null;
            }
        } catch (SQLException e){
            throw error(e);
        }
    }

    public void insert(Student s){
        String type = (s instanceof PolicyStudent) ? "POLICY" : "REGULAR";
        execute("INSERT INTO students (student_id, full_name, major, credit, type, paid) VALUES (?, ?, ?, ?, ?, ?)",
                s.getStudentId(), s.getFullName(), s.getMajor(), s.getCredit(), type, s.isPaid());
    }

    public void update(Student s){
        execute("UPDATE students SET full_name = ?, major = ?, credit = ? WHERE student_id = ?",
                s.getFullName(), s.getMajor(), s.getCredit(), s.getStudentId());
    }

    public void delete(String studentId){
        execute("DELETE FROM students WHERE student_id = ?", studentId);
    }

    public boolean markPaid(String studentId){
        return execute("UPDATE students SET paid = TRUE WHERE student_id = ? AND paid = FALSE", studentId) > 0;
    }

    private int execute(String sql, Object... params){
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)){
            for (int i = 0; i < params.length; i++)
                ps.setObject(i + 1, params[i]);
            return ps.executeUpdate();
        } catch (SQLException e){
            throw error(e);
        }
    }

    private Student toStudent(ResultSet rs) throws SQLException{
        String id = rs.getString("student_id");
        String name = rs.getString("full_name");
        String major = rs.getString("major");
        int credit = rs.getInt("credit");

        Student student = "POLICY".equals(rs.getString("type"))
                ? new PolicyStudent(id, name, major, credit)
                : new RegularStudent(id, name, major, credit);
        if (rs.getBoolean("paid"))
            student.paid();
        return student;
    }

    private TuitionException error(SQLException e){
        return new TuitionException("Database error: " + e.getMessage());
    }
}
