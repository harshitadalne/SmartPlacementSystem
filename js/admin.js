async function adminLogin() {
    const body = {
        email: document.getElementById('email').value.trim(),
        password: document.getElementById('password').value
    };
    if (!body.email || !body.password) {
        setMessage('message', 'Enter the configured admin email and password.');
        return;
    }
    try {
        await apiRequest('/api/admin/login', { method: 'POST', body });
        window.location.href = 'admin-dashboard.html';
    } catch (error) {
        setMessage('message', error.message);
    }
}

async function loadAdminDashboard() {
    try {
        const session = await apiRequest('/api/session');
        if (session.role !== 'admin') throw new Error('Admin sign-in required');
        const [stats, students, companies, jobs] = await Promise.all([
            apiRequest('/api/admin/stats'),
            apiRequest('/api/admin/students'),
            apiRequest('/api/admin/companies'),
            apiRequest('/api/admin/jobs')
        ]);
        document.getElementById('totalStudents').textContent = stats.students;
        document.getElementById('totalCompanies').textContent = stats.companies;
        document.getElementById('totalJobs').textContent = stats.jobs;
        document.getElementById('totalApplications').textContent = stats.applications;
        renderStudents(students);
        renderCompanies(companies);
        renderJobs(jobs);
    } catch (error) {
        window.location.href = 'admin-login.html';
    }
}

function renderStudents(students) {
    const tbody = document.getElementById('studentsTable');
    tbody.innerHTML = students.length ? students.map((student, index) => `
        <tr><td>${index + 1}</td><td>${escapeHtml(student.name)}</td>
        <td>${escapeHtml(student.email)}</td><td>${escapeHtml(student.skills || 'N/A')}</td></tr>`).join('')
        : '<tr><td colspan="4" style="text-align:center;">No students found</td></tr>';
}

function renderCompanies(companies) {
    const tbody = document.getElementById('companiesTable');
    tbody.innerHTML = companies.length ? companies.map((company, index) => `
        <tr><td>${index + 1}</td><td>${escapeHtml(company.name)}</td>
        <td>${escapeHtml(company.email)}</td><td>${escapeHtml(company.industry || 'N/A')}</td>
        <td>${escapeHtml(company.location || 'N/A')}</td></tr>`).join('')
        : '<tr><td colspan="5" style="text-align:center;">No companies found</td></tr>';
}

function renderJobs(jobs) {
    const tbody = document.getElementById('jobsTable');
    tbody.innerHTML = jobs.length ? jobs.map((job, index) => `
        <tr><td>${index + 1}</td><td>${escapeHtml(job.title)}</td>
        <td>${escapeHtml(job.location)}</td><td>${escapeHtml(job.salary || 'N/A')}</td></tr>`).join('')
        : '<tr><td colspan="4" style="text-align:center;">No jobs found</td></tr>';
}

async function logout() {
    await apiRequest('/api/logout', { method: 'POST' }).catch(() => {});
    window.location.href = 'index.html';
}

if (document.getElementById('totalStudents')) loadAdminDashboard();