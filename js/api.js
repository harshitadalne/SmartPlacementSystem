async function apiRequest(path, options = {}) {
    const request = {
        method: options.method || 'GET',
        credentials: 'same-origin',
        headers: {}
    };

    if (options.body !== undefined) {
        request.headers['Content-Type'] = 'application/json';
        request.body = JSON.stringify(options.body);
    }

    const response = await fetch(path, request);
    const payload = await response.json().catch(() => ({}));
    if (!response.ok) {
        throw new Error(payload.error || `Request failed (${response.status})`);
    }
    return payload;
}

function escapeHtml(value) {
    return String(value ?? '').replace(/[&<>"']/g, character => ({
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#39;'
    })[character]);
}

function setMessage(elementId, text, type = 'error') {
    const container = document.getElementById(elementId);
    if (!container) return;
    const message = document.createElement('div');
    message.className = type;
    message.textContent = text;
    container.replaceChildren(message);
}