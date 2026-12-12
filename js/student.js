async function register() {
    const body = {
        name: document.getElementById('name').value.trim(),
        email: document.getElementById('email').value.trim(),
        password: document.getElementById('password').value,
        skills: document.getElementById('skills').value.trim(),
        resume: document.getElementById('resume').value.trim()
    };
    if (!body.name || !body.email || !body.password) {
        setMessage('message', 'Please fill all required fields.');
        return;
    }
    try {
        await apiRequest('/api/students/register', { method: 'POST', body });
        window.location.href = 'student-dashboard.html';
    } catch (error) {
        setMessage('message', error.message);
    }
}

async function login() {
    const body = {
        email: document.getElementById('email').value.trim(),
        password: document.getElementById('password').value
    };
    if (!body.email || !body.password) {
        setMessage('message', 'Please fill all fields.');
        return;
    }
    try {
        await apiRequest('/api/students/login', { method: 'POST', body });
        window.location.href = 'student-dashboard.html';
    } catch (error) {
        setMessage('message', error.message);
    }
}

async function loadDashboard() {
    try {
        const student = await apiRequest('/api/session');
        if (student.role !== 'student') throw new Error('Student sign-in required');
        document.getElementById('studentName').textContent = student.name;
        await Promise.all([loadJobs(), loadApplications()]);
    } catch (error) {
        window.location.href = 'student-login.html';
    }
}

async function loadJobs() {
    const tbody = document.getElementById('jobsTable');
    try {
        const jobs = await apiRequest('/api/jobs');
        if (jobs.length === 0) {
            tbody.innerHTML = '<tr><td colspan="5" style="text-align:center;">No jobs available</td></tr>';
            return;
        }
        tbody.innerHTML = jobs.map(job => `
            <tr>
                <td>${escapeHtml(job.title)}</td>
                <td>${escapeHtml(job.companyName)}</td>
                <td>${escapeHtml(job.location)}</td>
                <td>${escapeHtml(job.salary)}</td>
                <td><button data-job-id="${Number(job.id)}" style="width:auto; padding:6px 14px;">Apply</button></td>
            </tr>`).join('');
        tbody.onclick = event => {
            const button = event.target.closest('button[data-job-id]');
            if (button) applyJob(Number(button.dataset.jobId));
        };
    } catch (error) {
        tbody.innerHTML = `<tr><td colspan="5" style="text-align:center;">${escapeHtml(error.message)}</td></tr>`;
    }
}

async function applyJob(jobId) {
    try {
        await apiRequest('/api/applications', { method: 'POST', body: { jobId } });
        alert('Application submitted.');
        await loadApplications();
    } catch (error) {
        alert(error.message);
    }
}

async function loadApplications() {
    const tbody = document.getElementById('applicationsTable');
    try {
        const applications = await apiRequest('/api/applications');
        if (applications.length === 0) {
            tbody.innerHTML = '<tr><td colspan="4" style="text-align:center;">No applications yet</td></tr>';
            return;
        }
        tbody.innerHTML = applications.map(application => `
            <tr>
                <td>${escapeHtml(application.jobTitle)}</td>
                <td>${escapeHtml(application.companyName)}</td>
                <td>${escapeHtml(application.status)}</td>
                <td>${escapeHtml(application.appliedAt)}</td>
            </tr>`).join('');
    } catch (error) {
        tbody.innerHTML = `<tr><td colspan="4" style="text-align:center;">${escapeHtml(error.message)}</td></tr>`;
    }
}

async function logout() {
    await apiRequest('/api/logout', { method: 'POST' }).catch(() => {});
    window.location.href = 'index.html';
}

if (document.getElementById('studentName')) loadDashboard();