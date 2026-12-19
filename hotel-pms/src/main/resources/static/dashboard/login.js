// Sign-in page of the staff dashboard. Already signed in (or login switched off) -> straight to the dashboard.
'use strict';

const form = document.getElementById('login-form');
const error = document.getElementById('login-error');
const button = document.getElementById('login-btn');

fetch('/dashboard/api/me').then(res => { if (res.ok) location.replace('/dashboard/index.html'); }).catch(() => {});

form.addEventListener('submit', async event => {
  event.preventDefault();
  error.textContent = '';
  const user = form.user.value.trim();
  const password = form.password.value;
  if (!user || !password) {
    error.textContent = 'Please enter your user name and password.';
    return;
  }
  button.disabled = true;
  button.textContent = 'Signing in…';
  try {
    const res = await fetch('/dashboard/api/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ user, password }),
    });
    if (res.ok) {
      location.replace('/dashboard/index.html');
      return;
    }
    const body = await res.json().catch(() => ({}));
    error.textContent = body.error === 'TOO_MANY_ATTEMPTS'
      ? 'Too many wrong attempts. Please wait 15 minutes and try again.'
      : 'Wrong user name or password.';
    form.password.value = '';
    form.password.focus();
  } catch (e) {
    error.textContent = 'The hotel system is not reachable. Please try again.';
  } finally {
    button.disabled = false;
    button.textContent = 'Sign in';
  }
});
