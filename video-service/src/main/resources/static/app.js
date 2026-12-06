// Interface mínima da FIAP X. Fala só com o gateway: /api/auth/* e /api/videos/*.
const STATUS_LABEL = { PENDING: 'Na fila', PROCESSING: 'Processando', COMPLETED: 'Concluído', FAILED: 'Falhou' };
const $ = (id) => document.getElementById(id);
let mode = 'login';
let refreshTimer = null;

const session = {
	get token() { return sessionStorage.getItem('token'); },
	get email() { return sessionStorage.getItem('email'); },
	save(token, email) { sessionStorage.setItem('token', token); sessionStorage.setItem('email', email); },
	clear() { sessionStorage.clear(); },
};

function setMessage(el, text, kind) {
	el.textContent = text || '';
	el.className = 'message' + (kind ? ' ' + kind : '');
}

async function api(path, options = {}) {
	const headers = { ...(options.headers || {}) };
	if (session.token) headers.Authorization = 'Bearer ' + session.token;
	const response = await fetch(path, { ...options, headers });
	if (response.status === 401 && session.token) { logout(); throw new Error('Sessão expirada. Entre novamente.'); }
	if (!response.ok) {
		let detail = response.statusText;
		try { detail = (await response.json()).detail || detail; } catch (_) { /* corpo vazio */ }
		throw new Error(detail);
	}
	return response;
}

function switchMode(newMode) {
	mode = newMode;
	$('tab-login').classList.toggle('active', mode === 'login');
	$('tab-register').classList.toggle('active', mode === 'register');
	$('name-field').hidden = mode === 'login';
	$('auth-submit').textContent = mode === 'login' ? 'Entrar' : 'Criar conta';
	setMessage($('auth-message'));
}

async function onAuthSubmit(event) {
	event.preventDefault();
	const email = $('email').value;
	const password = $('password').value;
	try {
		if (mode === 'register') {
			await api('/api/auth/register', {
				method: 'POST', headers: { 'Content-Type': 'application/json' },
				body: JSON.stringify({ name: $('name').value, email, password }),
			});
		}
		const response = await api('/api/auth/login', {
			method: 'POST', headers: { 'Content-Type': 'application/json' },
			body: JSON.stringify({ email, password }),
		});
		const { accessToken } = await response.json();
		session.save(accessToken, email.trim().toLowerCase());
		showApp();
	} catch (e) {
		setMessage($('auth-message'), e.message, 'error');
	}
}

function onUploadSubmit(event) {
	event.preventDefault();
	const files = $('files').files;
	if (!files.length) return;
	const form = new FormData();
	for (const file of files) form.append('files', file);

	// XMLHttpRequest para mostrar o progresso do envio de arquivos grandes.
	const xhr = new XMLHttpRequest();
	const progress = $('upload-progress');
	xhr.open('POST', '/api/videos');
	xhr.setRequestHeader('Authorization', 'Bearer ' + session.token);
	xhr.upload.onprogress = (e) => { if (e.lengthComputable) progress.value = (e.loaded / e.total) * 100; };
	xhr.onload = () => {
		progress.hidden = true;
		if (xhr.status === 202) {
			const videos = JSON.parse(xhr.responseText);
			setMessage($('upload-message'), videos.length + ' vídeo(s) na fila de processamento.', 'success');
			$('upload-form').reset();
			loadVideos();
		} else {
			let detail = 'Falha no envio (' + xhr.status + ')';
			try { detail = JSON.parse(xhr.responseText).detail || detail; } catch (_) { /* sem corpo */ }
			setMessage($('upload-message'), detail, 'error');
		}
	};
	xhr.onerror = () => { progress.hidden = true; setMessage($('upload-message'), 'Erro de conexão', 'error'); };
	progress.value = 0;
	progress.hidden = false;
	setMessage($('upload-message'), 'Enviando...');
	xhr.send(form);
}

function formatBytes(bytes) {
	if (!bytes) return '-';
	const units = ['B', 'KB', 'MB', 'GB'];
	const i = Math.min(Math.floor(Math.log(bytes) / Math.log(1024)), units.length - 1);
	return (bytes / Math.pow(1024, i)).toFixed(1) + ' ' + units[i];
}

function cell(row, content) {
	const td = document.createElement('td');
	if (content instanceof Node) td.appendChild(content); else td.textContent = content;
	row.appendChild(td);
	return td;
}

async function loadVideos() {
	try {
		const videos = await (await api('/api/videos')).json();
		const tbody = $('videos');
		tbody.replaceChildren();
		$('empty').hidden = videos.length > 0;
		for (const video of videos) {
			const row = document.createElement('tr');
			cell(row, video.filename + ' (' + formatBytes(video.sizeBytes) + ')');
			const status = document.createElement('span');
			status.className = 'badge ' + video.status;
			status.textContent = STATUS_LABEL[video.status] || video.status;
			const statusCell = cell(row, status);
			if (video.failureReason) {
				const reason = document.createElement('span');
				reason.className = 'reason';
				reason.textContent = video.failureReason;
				statusCell.appendChild(reason);
			}
			cell(row, video.frameCount ?? '-');
			cell(row, new Date(video.createdAt).toLocaleString('pt-BR'));
			if (video.downloadUrl) {
				const button = document.createElement('button');
				button.className = 'link';
				button.textContent = 'Baixar .zip (' + formatBytes(video.zipSizeBytes) + ')';
				button.onclick = () => download(video);
				cell(row, button);
			} else {
				cell(row, '');
			}
			tbody.appendChild(row);
		}
	} catch (e) {
		setMessage($('upload-message'), e.message, 'error');
	}
}

async function download(video) {
	const blob = await (await api(video.downloadUrl)).blob();
	const url = URL.createObjectURL(blob);
	const a = document.createElement('a');
	a.href = url;
	a.download = video.filename.replace(/\.[^.]+$/, '') + '_frames.zip';
	a.click();
	URL.revokeObjectURL(url);
}

function showApp() {
	$('auth-view').hidden = true;
	$('app-view').hidden = false;
	$('session').hidden = false;
	$('user-email').textContent = session.email;
	loadVideos();
	refreshTimer = setInterval(loadVideos, 3000);
}

function logout() {
	session.clear();
	clearInterval(refreshTimer);
	$('auth-view').hidden = false;
	$('app-view').hidden = true;
	$('session').hidden = true;
}

$('tab-login').onclick = () => switchMode('login');
$('tab-register').onclick = () => switchMode('register');
$('auth-form').onsubmit = onAuthSubmit;
$('upload-form').onsubmit = onUploadSubmit;
$('logout').onclick = logout;
if (session.token) showApp();
