package dao;

import model.Company;
import util.DBConnection;
import util.PasswordHasher;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class CompanyDAO {

    // Register new company
    public boolean registerCompany(Company company) {
        String query = "INSERT INTO companies (name, email, password, industry, location) VALUES (?, ?, ?, ?, ?)";
        try {
            Connection con = DBConnection.getConnection();
            PreparedStatement ps = con.prepareStatement(query);
            ps.setString(1, company.getName());
            ps.setString(2, company.getEmail());
            ps.setString(3, PasswordHasher.hash(company.getPassword()));
            ps.setString(4, company.getIndustry());
            ps.setString(5, company.getLocation());
            int rows = ps.executeUpdate();
            return rows > 0;
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
            return false;
        }
    }

    // Login company
    public Company loginCompany(String email, String password) {
        String query = "SELECT * FROM companies WHERE email=?";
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
                int companyId = rs.getInt("id");
                if (PasswordHasher.needsUpgrade(storedPassword)) {
                    try (PreparedStatement update = con.prepareStatement(
                            "UPDATE companies SET password=? WHERE id=?")) {
                        update.setString(1, PasswordHasher.hash(password));
                        update.setInt(2, companyId);
                        update.executeUpdate();
                    }
                }
                return new Company(
                        companyId,
                        rs.getString("name"),
                        rs.getString("email"),
                        null,
                        rs.getString("industry"),
                        rs.getString("location")
                );
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return null;
    }

    // Get all companies
    public List<Company> getAllCompanies() {
        List<Company> list = new ArrayList<>();
        String query = "SELECT id, name, email, industry, location FROM companies";
        try {
            Connection con = DBConnection.getConnection();
            Statement st = con.createStatement();
            ResultSet rs = st.executeQuery(query);
            while (rs.next()) {
                list.add(new Company(
                        rs.getInt("id"),
                        rs.getString("name"),
                        rs.getString("email"),
                        null,
                        rs.getString("industry"),
                        rs.getString("location")
                ));
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return list;
    }
}