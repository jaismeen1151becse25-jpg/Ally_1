function byId(id) {
    return document.getElementById(id);
}

var mode = 'login';

function setMode(next) {
    mode = next;
    var signup = mode === 'signup';

    byId('tabLogin').classList.toggle('active', !signup);
    byId('tabSignup').classList.toggle('active', signup);
    byId('tabLogin').setAttribute('aria-selected', String(!signup));
    byId('tabSignup').setAttribute('aria-selected', String(signup));

    byId('nameRow').hidden = !signup;
    byId('confirmRow').hidden = !signup;
    byId('password').autocomplete = signup ? 'new-password' : 'current-password';

    byId('formTitle').textContent = signup ? 'Create your account' : 'Welcome back';
    byId('formLead').textContent = signup ? 'It takes a few seconds. No ads, no spam.' : 'Log in to see your money.';
    byId('submit').textContent = signup ? 'Create account' : 'Log in';
    byId('switchText').firstChild.textContent = signup ? 'Already have an account? ' : 'New to Ally? ';
    byId('switchLink').textContent = signup ? 'Log in' : 'Create an account';

    showError('');
    history.replaceState(null, '', signup ? '?mode=signup' : location.pathname);
}

function showError(message, field) {
    var box = byId('error');
    box.textContent = message;
    box.hidden = !message;

    document.querySelectorAll('input').forEach(function (input) { input.classList.remove('bad'); });
    if (message && field) {
        byId(field).classList.add('bad');
        byId(field).focus();
    }
}

byId('tabLogin').onclick = function () { setMode('login'); };
byId('tabSignup').onclick = function () { setMode('signup'); };
byId('switchLink').onclick = function (e) {
    e.preventDefault();
    setMode(mode === 'login' ? 'signup' : 'login');
};

byId('showPw').onclick = function () {
    var field = byId('password');
    var show = field.type === 'password';
    field.type = show ? 'text' : 'password';
    this.textContent = show ? 'Hide' : 'Show';
    this.setAttribute('aria-label', show ? 'Hide password' : 'Show password');
};

byId('authForm').onsubmit = async function (e) {
    e.preventDefault();

    var name = byId('name').value.trim();
    var email = byId('email').value.trim();
    var password = byId('password').value;

    if (mode === 'signup' && !name) return showError('Please type your name', 'name');
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) return showError('Please type a valid email address', 'email');
    if (!password) return showError('Please type your password', 'password');
    if (mode === 'signup' && password.length < 6) return showError('Password must be at least 6 characters', 'password');
    if (mode === 'signup' && password !== byId('confirm').value) return showError('The two passwords are not the same', 'confirm');

    var button = byId('submit');
    var label = button.textContent;
    button.disabled = true;
    button.textContent = 'Please wait...';
    showError('');

    try {
        var response = await fetch('/api/auth/' + (mode === 'signup' ? 'register' : 'login'), {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ name: name, email: email, password: password })
        });
        var json = await response.json();

        if (!response.ok) {
            throw new Error(json.error || 'Something went wrong');
        }
        location.href = '/app.html';
    } catch (err) {
        showError(err.message === 'Failed to fetch' ? 'Cannot reach the Ally server. Is it running?' : err.message);
        button.disabled = false;
        button.textContent = label;
    }
};

setMode(new URLSearchParams(location.search).get('mode') === 'signup' ? 'signup' : 'login');
