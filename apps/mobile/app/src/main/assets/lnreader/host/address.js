// The addresses, as the URL standard reads them: LNReader takes them from react-native-url-polyfill.
var __ports = { 'http:': '80', 'https:': '443', 'ws:': '80', 'wss:': '443', 'ftp:': '21' };

function __escape(text, reserved) {
    return text.replace(reserved, character => {
        const code = character.codePointAt(0);
        if (code < 128) return '%' + code.toString(16).toUpperCase().padStart(2, '0');
        return code >= 0xD800 && code <= 0xDFFF ? '%EF%BF%BD' : encodeURIComponent(character);
    });
}
function __unescape(text, charset = 'utf-8') {
    if (!text.includes('%')) return text;
    if (/^utf-?8$/i.test(charset)) try { return decodeURIComponent(text); } catch { /* A stray % stays as it is written. */ }
    return text.replace(/(?:%[0-9a-f]{2})+/gi, run =>
        __decode(Uint8Array.from(run.slice(1).split('%'), pair => parseInt(pair, 16)), charset));
}
function __segments(path) {
    const kept = [], parts = path.split('/').slice(1);
    parts.forEach((part, at) => {
        const dots = part.replace(/%2e/gi, '.'), last = at === parts.length - 1;
        if (dots === '..') { kept.pop(); if (last) kept.push(''); }
        else if (dots === '.') { if (last) kept.push(''); }
        else kept.push(part);
    });
    return '/' + kept.join('/');
}

class URL {
    #at; #query;
    constructor(address, base) {
        const from = base === undefined ? null : base instanceof URL ? base.#at : URL.#read(String(base), null);
        this.#at = URL.#read(String(address), from);
        this.#query = new URLSearchParams(this.#at.search, text => { this.#at.search = text ? '?' + text : ''; });
    }
    static canParse(address, base) { try { new URL(address, base); return true; } catch { return false; } }
    static parse(address, base) { try { return new URL(address, base); } catch { return null; } }
    static createObjectURL() { throw new Error('Not supported'); }
    static revokeObjectURL() {}

    static #read(raw, base) {
        let rest = raw.replace(/^[\0-\x20]+|[\0-\x20]+$/g, '').replace(/[\t\r\n]/g, '');
        const at = { protocol: '', username: '', password: '', hostname: '', port: '', pathname: '', search: '', hash: '', opaque: false };
        const scheme = rest.match(/^([a-z][a-z0-9+.-]*):/i);
        const fail = () => { throw new TypeError('Invalid URL: ' + raw); };
        if (scheme) { at.protocol = scheme[0].toLowerCase(); rest = rest.slice(scheme[0].length); }
        else if (!base || (base.opaque && rest[0] !== '#')) fail();
        else at.protocol = base.protocol;

        const mark = rest.indexOf('#');
        if (mark >= 0) { at.hash = rest.slice(mark); rest = rest.slice(0, mark); }
        at.hash = at.hash.length > 1 ? '#' + __escape(at.hash.slice(1), /[\0-\x20\x7f"<>`]|[^\0-\x7f]/gu) : '';
        const special = at.protocol in __ports;
        const ask = rest.indexOf('?');
        let query = null;
        if (ask >= 0) { query = rest.slice(ask + 1); rest = rest.slice(0, ask); }
        if (query) at.search = '?' + __escape(query, special ? /[\0-\x20\x7f"#<>']|[^\0-\x7f]/gu : /[\0-\x20\x7f"#<>]|[^\0-\x7f]/gu);

        if (scheme && !special) {
            if (!rest.startsWith('//')) { at.opaque = !rest.startsWith('/'); at.pathname = rest; return at; }
        } else {
            rest = rest.replace(/\\/g, '/');
        }

        if (scheme && special && !(rest[0] !== '/' && base?.protocol === at.protocol)) rest = '//' + rest.replace(/^\/+/, '');
        if (rest.startsWith('//')) {
            const [, authority, path] = rest.match(/^\/\/([^/]*)(.*)$/s);
            URL.#authority(at, authority, special, fail);
            rest = path || (special ? '/' : '');
        } else {
            for (const part of ['username', 'password', 'hostname', 'port']) at[part] = base[part];
            if (!rest) {
                at.pathname = base.pathname;
                at.opaque = base.opaque;
                if (query === null) at.search = base.search;
                return at;
            }
            if (rest[0] !== '/') rest = base.pathname.slice(0, base.pathname.lastIndexOf('/') + 1) + rest;
        }
        at.pathname = rest && __segments(__escape(rest, /[\0-\x20\x7f"#<>?^`{}]|[^\0-\x7f]/gu));
        return at;
    }
    static #authority(at, text, special, fail) {
        const user = text.lastIndexOf('@');
        if (user >= 0) {
            const [name, ...secret] = text.slice(0, user).split(':');
            const reserved = /[\0-\x20\x7f"#<>?^`{}/:;=@[\\\]|]|[^\0-\x7f]/gu;
            at.username = __escape(name, reserved);
            at.password = __escape(secret.join(':'), reserved);
            text = text.slice(user + 1);
        }
        const parts = text.match(/^(\[[0-9a-f:.]+\]|[^:]*)(?::(\d*))?$/i);
        if (!parts || (special && !parts[1])) fail();
        let host = parts[1];
        if (special) {
            host = __unescape(host).toLowerCase();
            if (/[^\0-\x7f]/.test(host)) host = __host(host) || fail();
        }
        if (/[\0-\x20#/<>?@\\^|%]/.test(host) || Number(parts[2] || 0) > 65535) fail();
        at.hostname = host;
        at.port = parts[2] && String(Number(parts[2])) !== __ports[at.protocol] ? String(Number(parts[2])) : '';
    }

    get protocol() { return this.#at.protocol; }
    set protocol(text) { const name = String(text).replace(/:.*$/s, '').toLowerCase() + ':'; if (name in __ports) this.#at.protocol = name; }
    get username() { return this.#at.username; }
    set username(text) { this.#at.username = encodeURIComponent(text); }
    get password() { return this.#at.password; }
    set password(text) { this.#at.password = encodeURIComponent(text); }
    get hostname() { return this.#at.hostname; }
    set hostname(text) { this.#move('//' + text + (this.port && ':' + this.port)); }
    get port() { return this.#at.port; }
    set port(text) { this.#at.port = String(text) === __ports[this.protocol] ? '' : String(text).replace(/\D.*$/s, ''); }
    get host() { return this.hostname + (this.port && ':' + this.port); }
    set host(text) { this.#move('//' + text); }
    #move(authority) {
        try {
            const next = URL.#read(this.protocol + authority, null);
            this.#at.hostname = next.hostname;
            this.#at.port = next.port;
        } catch { /* As in a browser, an address that cannot be read changes nothing. */ }
    }
    get origin() { return this.protocol in __ports ? this.protocol + '//' + this.host : 'null'; }
    get pathname() { return this.#at.pathname; }
    set pathname(text) { this.#at.pathname = URL.#read('/' + String(text).replace(/^\//, '').replace(/\?/g, '%3F').replace(/#/g, '%23'), this.#at).pathname; }
    get search() { return this.#at.search; }
    set search(text) {
        const query = String(text).replace(/^\?/, '');
        this.#at.search = query && URL.#read('?' + query.replace(/#/g, '%23'), this.#at).search;
        this.#query.read(this.#at.search);
    }
    get searchParams() { return this.#query; }
    get hash() { return this.#at.hash; }
    set hash(text) { const mark = String(text).replace(/^#/, ''); this.#at.hash = mark && URL.#read('#' + mark, this.#at).hash; }
    get href() {
        const user = this.username || this.password ? this.username + (this.password && ':' + this.password) + '@' : '';
        const slashes = this.protocol in __ports || this.hostname ? '//' : '';
        return this.protocol + slashes + user + this.host + this.pathname + this.search + this.hash;
    }
    set href(text) { this.#at = URL.#read(String(text), null); this.#query.read(this.#at.search); }
    toString() { return this.href; }
    toJSON() { return this.href; }
}

class URLSearchParams {
    #pairs = []; #changed;
    constructor(from, changed) {
        if (from != null && typeof from === 'object') {
            const pairs = typeof from[Symbol.iterator] === 'function' ? from : Object.entries(from);
            for (const [name, value] of pairs) this.#pairs.push([String(name), String(value)]);
        } else if (from != null) {
            this.read(String(from));
        }
        this.#changed = changed;
    }
    read(query) {
        const plain = text => __unescape(text.replace(/\+/g, ' '));
        this.#pairs = query.replace(/^\?/, '').split('&').filter(Boolean).map(pair => {
            const at = pair.indexOf('=');
            return at < 0 ? [plain(pair), ''] : [plain(pair.slice(0, at)), plain(pair.slice(at + 1))];
        });
    }
    #told() { this.#changed?.(this.toString()); }
    get size() { return this.#pairs.length; }
    get(name) { return this.#pairs.find(pair => pair[0] === String(name))?.[1] ?? null; }
    getAll(name) { return this.#pairs.filter(pair => pair[0] === String(name)).map(pair => pair[1]); }
    has(name) { return this.#pairs.some(pair => pair[0] === String(name)); }
    append(name, value) { this.#pairs.push([String(name), String(value)]); this.#told(); }
    set(name, value) {
        const first = this.#pairs.find(pair => pair[0] === String(name));
        if (!first) return this.append(name, value);
        first[1] = String(value);
        this.#pairs = this.#pairs.filter(pair => pair === first || pair[0] !== first[0]);
        this.#told();
    }
    delete(name) { this.#pairs = this.#pairs.filter(pair => pair[0] !== String(name)); this.#told(); }
    sort() { this.#pairs.sort((a, b) => a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0); this.#told(); }
    forEach(callback, context) { this.#pairs.forEach(([name, value]) => callback.call(context, value, name, this)); }
    *entries() { for (const pair of this.#pairs) yield pair.slice(); }
    *keys() { for (const pair of this.#pairs) yield pair[0]; }
    *values() { for (const pair of this.#pairs) yield pair[1]; }
    [Symbol.iterator]() { return this.entries(); }
    toString() {
        const form = text => encodeURIComponent(text.toWellFormed?.() ?? text).replace(/%20/g, '+')
            .replace(/[!'()~]/g, character => '%' + character.charCodeAt(0).toString(16).toUpperCase());
        return this.#pairs.map(pair => pair.map(form).join('=')).join('&');
    }
}
