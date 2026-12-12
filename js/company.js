async function companyRegister() {
    const body = {
        name: document.getElementById('name').value.trim(),
        email: document.getElementById('email').value.trim(),
        password: document.getElementById('password').value,
        industry: document.getElementById('industry').value.trim(),
        location: document.getElementById('location').value.trim()
    };
    if (!body.name || !body.email || !body.password) {
        setMessage('message', 'Please fill all required fields.');
        return;
    }
    try {
        await apiRequest('/api/companies/register', { method: 'POST', body });
        window.location.href = 'company-dashboard.html';
    } catch (error) {
        setMessage('message', error.message);
    }
}

async function companyLogin() {
    const body = {
        email: document.getElementById('email').value.trim(),
        password: document.getElementById('password').value
    };
    if (!body.email || !body.password) {
        setMessage('message', 'Please fill all fields.');
        return;
    }
    try {
        await apiRequest('/api/companies/login', { method: 'POST', body });
        window.location.href = 'company-dashboard.html';
    } catch (error) {
        setMessage('message', error.message);
    }
}

async function loadCompanyDashboard() {
    try {
        const company = await apiRequest('/api/session');
        if (company.role !== 'company') throw new Error('Company sign-in required');
        document.getElementById('companyName').textContent = company.name;
        await loadPostedJobs();
    } catch (error) {
        window.location.href = 'company-login.html';
    }
}

async function postJob() {
    const body = {
        title: document.getElementById('title').value.trim(),
        description: document.getElementById('description').value.trim(),
        salary: document.getElementById('salary').value.trim(),
        location: document.getElementById('location').value.trim()
    };
    if (!body.title || !body.location) {
        setMessage('message', 'Please fill all required fields.');
        return;
    }
    try {
        await apiRequest('/api/jobs', { method: 'POST', body });
        setMessage('message', 'Job posted successfully.', 'success');
        ['title', 'description', 'salary', 'location'].forEach(id => {
            document.getElementById(id).value = '';
        });
        await loadPostedJobs();
    } catch (error) {
        setMessage('message', error.message);
    }
}

async function loadPostedJobs() {
    const tbody = document.getElementById('jobsTable');
    try {
        const [jobs, applications] = await Promise.all([
            apiRequest('/api/jobs/mine'),
            apiRequest('/api/applications')
        ]);
        if (jobs.length === 0) {
            tbody.innerHTML = '<tr><td colspan="4" style="text-align:center;">No jobs posted yet</td></tr>';
            return;
        }
        const counts = new Map();
        applications.forEach(application => {
            counts.set(application.jobId, (counts.get(application.jobId) || 0) + 1);
        });
        tbody.innerHTML = jobs.map(job => `
            <tr>
                <td>${escapeHtml(job.title)}</td>
                <td>${escapeHtml(job.location)}</td>
                <td>${escapeHtml(job.salary)}</td>
                <td>${counts.get(job.id) || 0} application(s)</td>
            </tr>`).join('');
    } catch (error) {
        tbody.innerHTML = `<tr><td colspan="4" style="text-align:center;">${escapeHtml(error.message)}</td></tr>`;
    }
}

async function logout() {
    await apiRequest('/api/logout', { method: 'POST' }).catch(() => {});
    window.location.href = 'index.html';
}

if (document.getElementById('companyName')) loadCompanyDashboard();