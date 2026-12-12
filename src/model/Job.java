package model;

public class Job {

    private int id;
    private int companyId;
    private String title;
    private String description;
    private String salary;
    private String location;

    public Job(int id, int companyId, String title, String description, String salary, String location) {
        this.id = id;
        this.companyId = companyId;
        this.title = title;
        this.description = description;
        this.salary = salary;
        this.location = location;
    }

    public Job() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getCompanyId() { return companyId; }
    public void setCompanyId(int companyId) { this.companyId = companyId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getSalary() { return salary; }
    public void setSalary(String salary) { this.salary = salary; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
}