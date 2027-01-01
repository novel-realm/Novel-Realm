// The network of a program, as the fetch of React Native: any method, header and host, and the answer whatever its code.
class Headers {
    #values = new Map();
    constructor(from) {
        if (from instanceof Headers || Array.isArray(from)) for (const [name, value] of from) this.append(name, value);
        else if (from) for (const name of Object.keys(from)) if (from[name] !== undefined) this.append(name, from[name]);
    }
    get(name) { return this.#values.get(String(name).toLowerCase()) ?? null; }
    has(name) { return this.#values.has(String(name).toLowerCase()); }
    set(name, value) { this.#values.set(String(name).toLowerCase(), String(value).trim()); }
    append(name, value) { this.set(name, this.has(name) ? this.get(name) + ', ' + value : value); }
    delete(name) { this.#values.delete(String(name).toLowerCase()); }
    forEach(callback, context) { this.#values.forEach((value, name) => callback.call(context, value, name, this)); }
    entries() { return this.#values.entries(); }
    keys() { return this.#values.keys(); }
    values() { return this.#values.values(); }
    [Symbol.iterator]() { return this.entries(); }
}

class FormData {
    #parts = [];
    append(name, value) { this.#parts.push([String(name), value instanceof Blob ? value : String(value)]); }
    set(name, value) { this.delete(name); this.append(name, value); }
    delete(name) { this.#parts = this.#parts.filter(part => part[0] !== String(name)); }
    get(name) { return this.#parts.find(part => part[0] === String(name))?.[1] ?? null; }
    getAll(name) { return this.#parts.filter(part => part[0] === String(name)).map(part => part[1]); }
    has(name) { return this.#parts.some(part => part[0] === String(name)); }
    forEach(callback, context) { this.#parts.forEach(([name, value]) => callback.call(context, value, name, this)); }
    *entries() { yield* this.#parts; }
    *keys() { for (const part of this.#parts) yield part[0]; }
    *values() { for (const part of this.#parts) yield part[1]; }
    [Symbol.iterator]() { return this.entries(); }
    encode(boundary) {
        const lines = [], quote = text => text.replace(/\r?\n/g, '%0D%0A').replace(/"/g, '%22');
        for (const [name, value] of this.#parts) {
            const file = value instanceof Blob ? '; filename="blob"\r\nContent-Type: ' + (value.type || 'application/octet-stream') : '';
            lines.push('--' + boundary + '\r\nContent-Disposition: form-data; name="' + quote(name) + '"' + file + '\r\n\r\n', value, '\r\n');
        }
        return new Blob([...lines, '--' + boundary + '--\r\n']).octets;
    }
}

// The page stays in Kotlin until the program reads it, once, as text or as octets.
class Response {
    #page; #type; #used = false;
    constructor(page, answer) {
        this.#page = page;
        this.status = answer.status ?? 200;
        this.statusText = answer.statusText ?? '';
        this.ok = this.status >= 200 && this.status < 300;
        this.url = answer.url ?? '';
        this.redirected = !!answer.redirected;
        this.type = 'default';
        this.headers = new Headers(answer.headers);
        this.#type = this.headers.get('content-type') || '';
    }
    get bodyUsed() { return this.#used; }
    #take() {
        if (this.#used) throw new TypeError('Already read');
        this.#used = true;
        return this.#page;
    }
    async text() { return __text(this.#take()); }
    async json() { return JSON.parse(await this.text()); }
    async arrayBuffer() { return __octets(__body(this.#take())).slice().buffer; }
    async blob() { return new Blob([__body(this.#take())], { type: this.#type }); }
    clone() {
        if (this.#used) throw new TypeError('Already read');
        __keep(this.#page);
        return new Response(this.#page, this);
    }
}

class Request {
    constructor(from, init = {}) {
        const known = from instanceof Request ? from : {};
        this.url = known.url || String(from);
        this.method = String(init.method || known.method || 'GET').toUpperCase();
        this.headers = new Headers(init.headers || known.headers);
        this.body = init.body ?? known.body;
        this.signal = init.signal || known.signal;
    }
}

// A retry of the same form must have the same bytes within a call.
var __formBoundary;

function __outgoing(body, headers) {
    if (body == null) return undefined;
    let type = 'text/plain;charset=UTF-8', content = body;
    if (body instanceof URLSearchParams) {
        type = 'application/x-www-form-urlencoded;charset=UTF-8';
        content = body.toString();
    } else if (body instanceof FormData) {
        const boundary = __formBoundary ??= '----NovelRealm' + Math.random().toString(36).slice(2) + Date.now().toString(36);
        content = body.encode(boundary);
        headers.set('Content-Type', 'multipart/form-data; boundary=' + boundary);
    } else if (typeof body !== 'string') {
        type = body.type || 'application/octet-stream';
        content = __octets(body);
    }
    if (!headers.has('Content-Type')) headers.set('Content-Type', type);
    return content;
}

// Written so that its promise is one of those above: the promise of an async function is not.
function fetch(address, init) { return new Promise(done => done(__asked(address, init))); }

async function __asked(address, init) {
    const request = new Request(address, init), signal = request.signal, headers = request.headers;
    if (signal?.aborted) throw signal.reason;
    if (request.body != null && /^(GET|HEAD)$/.test(request.method)) throw new TypeError('Body not allowed for GET or HEAD requests');
    const body = __outgoing(request.body, headers);
    const sent = __fetch(request.url, request.method, JSON.stringify([...headers]), body)
        .catch(() => { throw new TypeError('Network request failed'); });
    const stopped = signal && new Promise((_, stop) => signal.addEventListener('abort', () => stop(signal.reason)));
    const answer = JSON.parse(await (stopped ? Promise.race([sent, stopped]) : sent));
    return new Response(answer.page, answer);
}
