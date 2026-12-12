package dao;

import model.Student;
import util.DBConnection;
import util.PasswordHasher;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class StudentDAO {

    // Register new student
    public boolean registerStudent(Student student) {
        String query = "INSERT INTO students (name, email, password, skills, resume) VALUES (?, ?, ?, ?, ?)";
        try {
            Connection con = DBConnection.getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ps.setString(1, student.getName());
            ps.setString(2, student.getEmail());
            ps.setString(3, PasswordHasher.hash(student.getPassword()));
            ps.setString(4, student.getSkills());
            ps.setString(5, student.getResume());
            int rows = ps.executeUpdate();
            return rows > 0;
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
            return false;
        }
    }

    // Login student
    public Student loginStudent(String email, String password) {
        String query = "SELECT * FROM students WHERE email=?";
        try {
            Connection con = DBConnection.getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ps.setString(1, email);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                String storedPassword = rs.getString("password");
                if (!PasswordHasher.verify(password, storedPassword)) {
                    return null;
                }
                int studentId = rs.getInt("id");
                if (PasswordHasher.needsUpgrade(storedPassword)) {
                    try (PreparedStatement update = con.prepareStatement(
                            "UPDATE students SET password=? WHERE id=?")) {
                        update.setString(1, PasswordHasher.hash(password));
                        update.setInt(2, studentId);
                        update.executeUpdate();
                    }
                }
                return new Student(
                        studentId,
                        rs.getString("name"),
                        rs.getString("email"),
                        null,
                        rs.getString("skills"),
                        rs.getString("resume")
                );
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return null;
    }

    // Get all students
    public List<Student> getAllStudents() {
        List<Student> list = new ArrayList<>();
        String query = "SELECT id, name, email, skills, resume FROM students";
        try {
            Connection con = DBConnection.getConnection();
            Statement st = con.createStatement();
            ResultSet rs = st.executeQuery(query);
            while (rs.next()) {
                list.add(new Student(
                        rs.getInt("id"),
                        rs.getString("name"),
                        rs.getString("email"),
                        null,
                        rs.getString("skills"),
                        rs.getString("resume")
                ));
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return list;
    }

    // Get student by ID
    public Student getStudentById(int id) {
        String query = "SELECT id, name, email, skills, resume FROM students WHERE id=?";
        try {
            Connection con = DBConnection.getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ps.setInt(1, id);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return new Student(
                        rs.getInt("id"),
                        rs.getString("name"),
                        rs.getString("email"),
                        null,
                        rs.getString("skills"),
                        rs.getString("resume")
                );
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return null;
    }
}