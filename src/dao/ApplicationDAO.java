package dao;

import model.Application;
import util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ApplicationDAO {

    // Apply for a job
    public boolean applyJob(Application application) {
        String query = "INSERT INTO applications (student_id, job_id, status) VALUES (?, ?, ?)";
        try {
            Connection con = DBConnection.getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ps.setInt(1, application.getStudentId());
            ps.setInt(2, application.getJobId());
            ps.setString(3, application.getStatus());
            int rows = ps.executeUpdate();
            return rows > 0;
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
            return false;
        }
    }

    // Get all applications by student
    public List<Application> getApplicationsByStudent(int studentId) {
        List<Application> list = new ArrayList<>();
        String query = "SELECT * FROM applications WHERE student_id=?";
        try {
            Connection con = DBConnection.getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ps.setInt(1, studentId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                list.add(new Application(
                        rs.getInt("id"),
                        rs.getInt("student_id"),
                        rs.getInt("job_id"),
                        rs.getString("status")
                ));
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return list;
    }

    // Get all applications by job
    public List<Application> getApplicationsByJob(int jobId) {
        List<Application> list = new ArrayList<>();
        String query = "SELECT * FROM applications WHERE job_id=?";
        try {
            Connection con = DBConnection.getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ps.setInt(1, jobId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                list.add(new Application(
                        rs.getInt("id"),
                        rs.getInt("student_id"),
                        rs.getInt("job_id"),
                        rs.getString("status")
                ));
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return list;
    }

    // Update application status
    public boolean updateStatus(int applicationId, String status) {
        String query = "UPDATE applications SET status=? WHERE id=?";
        try {
            Connection con = DBConnection.getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ps.setString(1, status);
            ps.setInt(2, applicationId);
            int rows = ps.executeUpdate();
            return rows > 0;
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
            return false;
        }
    }

    public List<Map<String, Object>> getStudentApplicationDetails(int studentId) {
        String query = "SELECT a.id, a.job_id, a.status, a.applied_at, j.title, j.location, "
                + "j.salary, c.name AS company_name FROM applications a "
                + "JOIN jobs j ON j.id=a.job_id JOIN companies c ON c.id=j.company_id "
                + "WHERE a.student_id=? ORDER BY a.applied_at DESC";
        List<Map<String, Object>> results = new ArrayList<>();
        try {
            Connection con = DBConnection.getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ps.setInt(1, studentId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", rs.getInt("id"));
                row.put("jobId", rs.getInt("job_id"));
                row.put("jobTitle", rs.getString("title"));
                row.put("companyName", rs.getString("company_name"));
                row.put("location", rs.getString("location"));
                row.put("salary", rs.getString("salary"));
                row.put("status", rs.getString("status"));
                row.put("appliedAt", rs.getTimestamp("applied_at").toString());
                results.add(row);
            }
        } catch (SQLException e) {
            System.err.println("Could not load student applications: " + e.getMessage());
        }
        return results;
    }

    public List<Map<String, Object>> getCompanyApplicationDetails(int companyId) {
        String query = "SELECT a.id, a.job_id, a.status, a.applied_at, j.title, j.location, "
                + "s.id AS student_id, s.name AS student_name, s.email AS student_email, s.skills "
                + "FROM applications a JOIN jobs j ON j.id=a.job_id "
                + "JOIN students s ON s.id=a.student_id WHERE j.company_id=? "
                + "ORDER BY a.applied_at DESC";
        List<Map<String, Object>> results = new ArrayList<>();
        try {
            Connection con = DBConnection.getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ps.setInt(1, companyId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", rs.getInt("id"));
                row.put("jobId", rs.getInt("job_id"));
                row.put("jobTitle", rs.getString("title"));
                row.put("location", rs.getString("location"));
                row.put("studentId", rs.getInt("student_id"));
                row.put("studentName", rs.getString("student_name"));
                row.put("studentEmail", rs.getString("student_email"));
                row.put("skills", rs.getString("skills"));
                row.put("status", rs.getString("status"));
                row.put("appliedAt", rs.getTimestamp("applied_at").toString());
                results.add(row);
            }
        } catch (SQLException e) {
            System.err.println("Could not load company applications: " + e.getMessage());
        }
        return results;
    }

    public boolean hasApplication(int studentId, int jobId) {
        String query = "SELECT 1 FROM applications WHERE student_id=? AND job_id=? LIMIT 1";
        try {
            Connection con = DBConnection.getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ps.setInt(1, studentId);
            ps.setInt(2, jobId);
            return ps.executeQuery().next();
        } catch (SQLException e) {
            System.err.println("Could not check existing application: " + e.getMessage());
            return false;
        }
    }

    public boolean updateStatusForCompany(int applicationId, int companyId, String status) {
        String query = "UPDATE applications a JOIN jobs j ON j.id=a.job_id "
                + "SET a.status=? WHERE a.id=? AND j.company_id=?";
        try {
            Connection con = DBConnection.getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ps.setString(1, status);
            ps.setInt(2, applicationId);
            ps.setInt(3, companyId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("Could not update application status: " + e.getMessage());
            return false;
        }
    }

    public int countAllApplications() {
        try {
            Connection con = DBConnection.getConnection();
            Statement statement = con.createStatement();
            ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM applications");
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            System.err.println("Could not count applications: " + e.getMessage());
            return 0;
        }
    }
}