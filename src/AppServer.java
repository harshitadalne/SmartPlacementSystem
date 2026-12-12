import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dao.ApplicationDAO;
import dao.CompanyDAO;
import dao.JobDAO;
import dao.StudentDAO;
import model.Application;
import model.Company;
import model.Job;
import model.Student;
import util.DBConnection;
import util.Json;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

public class AppServer {

    private static final int MAX_REQUEST_BYTES = 64 * 1024;
    private static final String SESSION_COOKIE = "smartplacement_session";
    private static final Map<String, Session> SESSIONS = new ConcurrentHashMap<>();
    private final StudentDAO studentDAO = new StudentDAO();
    private final CompanyDAO companyDAO = new CompanyDAO();
    private final JobDAO jobDAO = new JobDAO();
    private final ApplicationDAO applicationDAO = new ApplicationDAO();

    public static void main(String[] args) throws IOException {
        int port = readPort();
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        AppServer app = new AppServer();
        server.createContext("/", app::handle);
        server.setExecutor(Executors.newFixedThreadPool(
                Math.max(4, Runtime.getRuntime().availableProcessors())));
        server.start();
        System.out.println("SmartPlacementSystem is running at http://localhost:" + port);
    }

    private static int readPort() {
        String configured = System.getenv("PORT");
        if (configured == null || configured.isBlank()) return 8080;
        try {
            int port = Integer.parseInt(configured);
            if (port < 1 || port > 65535) throw new NumberFormatException();
            return port;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("PORT must be a valid TCP port", exception);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("X-Frame-Options", "DENY");
        try {
            String path = exchange.getRequestURI().getPath();
            if (path.startsWith("/api/")) {
                exchange.getResponseHeaders().set("Cache-Control", "no-store");
                handleApi(exchange, path, exchange.getRequestMethod());
            } else {
                serveStatic(exchange, path);
            }
        } catch (ApiException exception) {
            sendJson(exchange, exception.status, object("error", exception.getMessage()));
        } catch (IllegalArgumentException exception) {
            sendJson(exchange, 400, object("error", exception.getMessage()));
        } catch (Exception exception) {
            System.err.println("Request failed: " + exception.getMessage());
            sendJson(exchange, 500, object("error", "The server could not complete the request"));
        } finally {
            exchange.close();
        }
    }

    private void handleApi(HttpExchange exchange, String path, String method) throws Exception {
        if (path.equals("/api/health") && method.equals("GET")) {
            var connection = DBConnection.getConnection();
            if (connection == null) {
                sendJson(exchange, 503, object("status", "unavailable", "database", "disconnected"));
                return;
            }
            try (connection) {
                sendJson(exchange, 200, object("status", "ok", "database", "connected"));
            }
            return;
        }
        if (path.equals("/api/session") && method.equals("GET")) {
            Session session = currentSession(exchange);
            if (session == null) throw new ApiException(401, "Sign in required");
            sendJson(exchange, 200, userJson(session));
            return;
        }
        if (path.equals("/api/logout") && method.equals("POST")) {
            String token = sessionToken(exchange);
            if (token != null) SESSIONS.remove(token);
            clearSessionCookie(exchange);
            sendJson(exchange, 200, object("ok", true));
            return;
        }
        if (path.equals("/api/students/register") && method.equals("POST")) {
            registerStudent(exchange);
            return;
        }
        if (path.equals("/api/students/login") && method.equals("POST")) {
            loginStudent(exchange);
            return;
        }
        if (path.equals("/api/companies/register") && method.equals("POST")) {
            registerCompany(exchange);
            return;
        }
        if (path.equals("/api/companies/login") && method.equals("POST")) {
            loginCompany(exchange);
            return;
        }
        if (path.equals("/api/admin/login") && method.equals("POST")) {
            loginAdmin(exchange);
            return;
        }
        if (path.equals("/api/jobs") && method.equals("GET")) {
            sendJson(exchange, 200, jobJson(jobDAO.getAllJobs()));
            return;
        }
        if (path.equals("/api/jobs") && method.equals("POST")) {
            Session session = requireRole(exchange, "company");
            Map<String, Object> input = readJson(exchange);
            Job job = new Job(0, session.id, requiredText(input, "title"),
                    optionalText(input, "description"), optionalText(input, "salary"),
                    requiredText(input, "location"));
            if (!jobDAO.addJob(job)) throw new ApiException(500, "Could not save the job");
            sendJson(exchange, 201, object("ok", true));
            return;
        }
        if (path.equals("/api/jobs/mine") && method.equals("GET")) {
            Session session = requireRole(exchange, "company");
            sendJson(exchange, 200, jobJson(jobDAO.getJobsByCompany(session.id)));
            return;
        }
        if (path.equals("/api/applications") && method.equals("GET")) {
            Session session = requireSession(exchange);
            if (session.role.equals("student")) {
                sendJson(exchange, 200, applicationDAO.getStudentApplicationDetails(session.id));
            } else if (session.role.equals("company")) {
                sendJson(exchange, 200, applicationDAO.getCompanyApplicationDetails(session.id));
            } else {
                throw new ApiException(403, "This account cannot view applications");
            }
            return;
        }
        if (path.equals("/api/applications") && method.equals("POST")) {
            Session session = requireRole(exchange, "student");
            int jobId = requiredInt(readJson(exchange), "jobId");
            if (jobDAO.getJobById(jobId) == null) throw new ApiException(404, "Job not found");
            if (applicationDAO.hasApplication(session.id, jobId)) {
                throw new ApiException(409, "You have already applied for this job");
            }
            Application application = new Application(0, session.id, jobId, "Pending");
            if (!applicationDAO.applyJob(application)) {
                throw new ApiException(500, "Could not save the application");
            }
            sendJson(exchange, 201, object("ok", true));
            return;
        }
        if (path.startsWith("/api/applications/") && path.endsWith("/status")
                && method.equals("PUT")) {
            Session session = requireRole(exchange, "company");
            String[] parts = path.split("/");
            if (parts.length != 5) throw new ApiException(404, "Endpoint not found");
            int applicationId = parseId(parts[3]);
            String status = requiredText(readJson(exchange), "status");
            if (!List.of("Pending", "Reviewed", "Accepted", "Rejected").contains(status)) {
                throw new ApiException(400, "Invalid application status");
            }
            if (!applicationDAO.updateStatusForCompany(applicationId, session.id, status)) {
                throw new ApiException(404, "Application not found for this company");
            }
            sendJson(exchange, 200, object("ok", true));
            return;
        }
        if (path.startsWith("/api/admin/") && method.equals("GET")) {
            requireRole(exchange, "admin");
            handleAdminGet(exchange, path);
            return;
        }
        throw new ApiException(404, "Endpoint not found");
    }

    private void registerStudent(HttpExchange exchange) throws Exception {
        Map<String, Object> input = readJson(exchange);
        String email = requiredText(input, "email").toLowerCase();
        String password = requiredPassword(input);
        Student student = new Student(0, requiredText(input, "name"), email, password,
                optionalText(input, "skills"), optionalText(input, "resume"));
        if (!studentDAO.registerStudent(student)) throw new ApiException(409, "Email is already registered");
        Student saved = studentDAO.loginStudent(email, password);
        if (saved == null) throw new ApiException(500, "Account created but could not start a session");
        Session session = new Session("student", saved.getId(), saved.getName(), saved.getEmail());
        startSession(exchange, session);
        sendJson(exchange, 201, userJson(session));
    }

    private void loginStudent(HttpExchange exchange) throws Exception {
        Map<String, Object> input = readJson(exchange);
        Student student = studentDAO.loginStudent(requiredText(input, "email").toLowerCase(),
                requiredText(input, "password"));
        if (student == null) throw new ApiException(401, "Email or password is incorrect");
        Session session = new Session("student", student.getId(), student.getName(), student.getEmail());
        startSession(exchange, session);
        sendJson(exchange, 200, userJson(session));
    }

    private void registerCompany(HttpExchange exchange) throws Exception {
        Map<String, Object> input = readJson(exchange);
        String email = requiredText(input, "email").toLowerCase();
        String password = requiredPassword(input);
        Company company = new Company(0, requiredText(input, "name"), email, password,
                optionalText(input, "industry"), optionalText(input, "location"));
        if (!companyDAO.registerCompany(company)) throw new ApiException(409, "Email is already registered");
        Company saved = companyDAO.loginCompany(email, password);
        if (saved == null) throw new ApiException(500, "Account created but could not start a session");
        Session session = new Session("company", saved.getId(), saved.getName(), saved.getEmail());
        startSession(exchange, session);
        sendJson(exchange, 201, userJson(session));
    }

    private void loginCompany(HttpExchange exchange) throws Exception {
        Map<String, Object> input = readJson(exchange);
        Company company = companyDAO.loginCompany(requiredText(input, "email").toLowerCase(),
                requiredText(input, "password"));
        if (company == null) throw new ApiException(401, "Email or password is incorrect");
        Session session = new Session("company", company.getId(), company.getName(), company.getEmail());
        startSession(exchange, session);
        sendJson(exchange, 200, userJson(session));
    }

    private void loginAdmin(HttpExchange exchange) throws Exception {
        String configuredEmail = System.getenv("ADMIN_EMAIL");
        String configuredPassword = System.getenv("ADMIN_PASSWORD");
        if (configuredEmail == null || configuredPassword == null) {
            throw new ApiException(503, "Configure ADMIN_EMAIL and ADMIN_PASSWORD to enable admin sign-in");
        }
        Map<String, Object> input = readJson(exchange);
        String email = requiredText(input, "email");
        String password = requiredText(input, "password");
        if (!MessageDigest.isEqual(configuredEmail.getBytes(StandardCharsets.UTF_8),
                email.getBytes(StandardCharsets.UTF_8))
                || !MessageDigest.isEqual(configuredPassword.getBytes(StandardCharsets.UTF_8),
                password.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(401, "Email or password is incorrect");
        }
        Session session = new Session("admin", 0, "Administrator", configuredEmail);
        startSession(exchange, session);
        sendJson(exchange, 200, userJson(session));
    }

    private void handleAdminGet(HttpExchange exchange, String path) throws Exception {
        if (path.equals("/api/admin/students")) {
            List<Map<String, Object>> rows = new ArrayList<>();
            for (Student student : studentDAO.getAllStudents()) rows.add(studentJson(student));
            sendJson(exchange, 200, rows);
        } else if (path.equals("/api/admin/companies")) {
            List<Map<String, Object>> rows = new ArrayList<>();
            for (Company company : companyDAO.getAllCompanies()) rows.add(companyJson(company));
            sendJson(exchange, 200, rows);
        } else if (path.equals("/api/admin/jobs")) {
            sendJson(exchange, 200, jobJson(jobDAO.getAllJobs()));
        } else if (path.equals("/api/admin/stats")) {
            sendJson(exchange, 200, object(
                    "students", studentDAO.getAllStudents().size(),
                    "companies", companyDAO.getAllCompanies().size(),
                    "jobs", jobDAO.getAllJobs().size(),
                    "applications", applicationDAO.countAllApplications()));
        } else {
            throw new ApiException(404, "Endpoint not found");
        }
    }

    private List<Map<String, Object>> jobJson(List<Job> jobs) {
        List<Company> companies = companyDAO.getAllCompanies();
        List<Map<String, Object>> results = new ArrayList<>();
        for (Job job : jobs) {
            String companyName = "";
            for (Company company : companies) {
                if (company.getId() == job.getCompanyId()) {
                    companyName = company.getName();
                    break;
                }
            }
            results.add(object("id", job.getId(), "companyId", job.getCompanyId(),
                    "title", job.getTitle(), "description", job.getDescription(),
                    "salary", job.getSalary(), "location", job.getLocation(),
                    "companyName", companyName));
        }
        return results;
    }

    private static Map<String, Object> studentJson(Student student) {
        return object("id", student.getId(), "name", student.getName(), "email", student.getEmail(),
                "skills", student.getSkills(), "resume", student.getResume());
    }

    private static Map<String, Object> companyJson(Company company) {
        return object("id", company.getId(), "name", company.getName(), "email", company.getEmail(),
                "industry", company.getIndustry(), "location", company.getLocation());
    }

    private static Map<String, Object> userJson(Session session) {
        return object("id", session.id, "role", session.role, "name", session.name, "email", session.email);
    }

    private Session requireSession(HttpExchange exchange) throws ApiException {
        Session session = currentSession(exchange);
        if (session == null) throw new ApiException(401, "Sign in required");
        return session;
    }

    private Session requireRole(HttpExchange exchange, String role) throws ApiException {
        Session session = requireSession(exchange);
        if (!session.role.equals(role)) throw new ApiException(403, "Not allowed for this account");
        return session;
    }

    private static Session currentSession(HttpExchange exchange) {
        String token = sessionToken(exchange);
        return token == null ? null : SESSIONS.get(token);
    }

    private static String sessionToken(HttpExchange exchange) {
        List<String> cookies = exchange.getRequestHeaders().get("Cookie");
        if (cookies == null) return null;
        for (String cookieHeader : cookies) {
            for (String cookie : cookieHeader.split(";")) {
                String[] pair = cookie.trim().split("=", 2);
                if (pair.length == 2 && pair[0].equals(SESSION_COOKIE)) return pair[1];
            }
        }
        return null;
    }

    private static void startSession(HttpExchange exchange, Session session) {
        String token = UUID.randomUUID().toString();
        SESSIONS.put(token, session);
        String cookie = SESSION_COOKIE + "=" + token + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=86400";
        if ("https".equalsIgnoreCase(exchange.getRequestHeaders().getFirst("X-Forwarded-Proto"))) {
            cookie += "; Secure";
        }
        exchange.getResponseHeaders().add("Set-Cookie", cookie);
    }

    private static void clearSessionCookie(HttpExchange exchange) {
        exchange.getResponseHeaders().add("Set-Cookie",
                SESSION_COOKIE + "=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0");
    }

    private static Map<String, Object> readJson(HttpExchange exchange) throws IOException, ApiException {
        byte[] body = exchange.getRequestBody().readNBytes(MAX_REQUEST_BYTES + 1);
        if (body.length > MAX_REQUEST_BYTES) throw new ApiException(413, "Request body is too large");
        if (body.length == 0) throw new ApiException(400, "A JSON request body is required");
        try {
            return Json.parseObject(new String(body, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(400, "Invalid JSON request body");
        }
    }

    private static String requiredText(Map<String, Object> input, String key) throws ApiException {
        Object value = input.get(key);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new ApiException(400, key + " is required");
        }
        return text.trim();
    }

    private static String requiredPassword(Map<String, Object> input) throws ApiException {
        String password = requiredText(input, "password");
        if (password.length() < 8 || password.length() > 128) {
            throw new ApiException(400, "Password must be between 8 and 128 characters");
        }
        return password;
    }

    private static String optionalText(Map<String, Object> input, String key) {
        Object value = input.get(key);
        return value instanceof String text && !text.isBlank() ? text.trim() : null;
    }

    private static int requiredInt(Map<String, Object> input, String key) throws ApiException {
        Object value = input.get(key);
        if (!(value instanceof Number number)) throw new ApiException(400, key + " must be an integer");
        try {
            int parsed = new java.math.BigDecimal(number.toString()).intValueExact();
            if (parsed < 1) throw new ArithmeticException();
            return parsed;
        } catch (ArithmeticException exception) {
            throw new ApiException(400, key + " must be a positive integer");
        }
    }

    private static int parseId(String value) throws ApiException {
        try {
            int id = Integer.parseInt(value);
            if (id > 0) return id;
        } catch (NumberFormatException ignored) {
            // Report malformed path IDs as client errors.
        }
        throw new ApiException(400, "Invalid ID");
    }

    private static void sendJson(HttpExchange exchange, int status, Object value) throws IOException {
        byte[] body = Json.stringify(value).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    private static void serveStatic(HttpExchange exchange, String requestPath) throws IOException {
        if (!exchange.getRequestMethod().equals("GET") && !exchange.getRequestMethod().equals("HEAD")) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }
        Path root = Paths.get("").toAbsolutePath().normalize();
        Path base;
        String relative;
        if (requestPath.equals("/") || requestPath.equals("/index.html")) {
            base = root.resolve("html");
            relative = "index.html";
        } else if (requestPath.startsWith("/css/")) {
            base = root.resolve("css");
            relative = requestPath.substring("/css/".length());
        } else if (requestPath.startsWith("/js/")) {
            base = root.resolve("js");
            relative = requestPath.substring("/js/".length());
        } else if (requestPath.startsWith("/html/")) {
            base = root.resolve("html");
            relative = requestPath.substring("/html/".length());
        } else if (requestPath.endsWith(".html")) {
            base = root.resolve("html");
            relative = requestPath.substring(1);
        } else {
            sendNotFound(exchange);
            return;
        }
        Path file = base.resolve(relative).normalize();
        if (!file.startsWith(base.normalize()) || !Files.isRegularFile(file)) {
            sendNotFound(exchange);
            return;
        }
        byte[] content = Files.readAllBytes(file);
        exchange.getResponseHeaders().set("Content-Type", contentType(file));
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        exchange.sendResponseHeaders(200, exchange.getRequestMethod().equals("HEAD") ? -1 : content.length);
        if (exchange.getRequestMethod().equals("GET")) exchange.getResponseBody().write(content);
    }

    private static String contentType(Path file) {
        String name = file.getFileName().toString().toLowerCase();
        if (name.endsWith(".html")) return "text/html; charset=utf-8";
        if (name.endsWith(".css")) return "text/css; charset=utf-8";
        if (name.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (name.endsWith(".svg")) return "image/svg+xml";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    private static void sendNotFound(HttpExchange exchange) throws IOException {
        byte[] body = "Not found".getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(404, body.length);
        exchange.getResponseBody().write(body);
    }

    private static Map<String, Object> object(Object... values) {
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        for (int index = 0; index < values.length; index += 2) {
            result.put((String) values[index], values[index + 1]);
        }
        return result;
    }

    private record Session(String role, int id, String name, String email) {}

    private static final class ApiException extends Exception {
        private final int status;

        private ApiException(int status, String message) {
            super(message);
            this.status = status;
        }
    }
}