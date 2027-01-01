// What React Native gives a program outside of its modules, which a bare engine lacks: the timers, the texts, the
// octets and the signals. The names that start with __ are the doors to Kotlin and the helpers of these files.
var window = globalThis, self = globalThis, global = globalThis;
var navigator = { product: 'ReactNative' };
var performance = { now: () => Date.now() };
var console = { log() {}, warn() {}, error() {}, info() {}, debug() {}, trace() {} };

// The engine ends a call on the first promise that fails with nobody listening. A phone only notes it, and programs do
// leave some behind them: a request sent for later, an index asked early. So each promise gets a listener of its own.
var Promise = (function (Native) {
    const then = Native.prototype.then, heard = promise => { then.call(promise, undefined, () => {}); return promise; };
    Native.prototype.then = function (done, failed) { return heard(then.call(this, done, failed)); };
    return new Proxy(Native, { construct: (target, args, made) => heard(Reflect.construct(target, args, made)) });
})(globalThis.Promise);

// A timer waits in Kotlin. Those still pending when the program answers are dropped there, or they would hold the answer.
var __timers = { last: 0, live: new Set() };

function __timer(callback, wait, args, again) {
    if (typeof callback !== 'function') return 0;
    const id = ++__timers.last;
    const turn = () => __delay(id, Math.max(again ? 4 : 0, Number(wait) || 0)).then(due => {
        if (!due || !__timers.live.has(id)) return;
        if (!again) __timers.live.delete(id);
        try { callback(...args); } catch (error) { console.error(error); }
        if (again && __timers.live.has(id)) turn();
    });
    __timers.live.add(id);
    turn();
    return id;
}
function setTimeout(callback, wait, ...args) { return __timer(callback, wait, args, false); }
function setInterval(callback, wait, ...args) { return __timer(callback, wait, args, true); }
function setImmediate(callback, ...args) { return __timer(callback, 0, args, false); }
function clearTimeout(id) { if (__timers.live.delete(id)) __cancel(id); }
var clearInterval = clearTimeout, clearImmediate = clearTimeout;
function queueMicrotask(callback) { Promise.resolve().then(callback); }

function atob(text) { return __atob(String(text)); }
function btoa(text) { return __btoa(String(text)); }

function __octets(data) {
    if (data == null) return new Uint8Array(0);
    if (data instanceof Blob) return data.octets;
    if (data instanceof ArrayBuffer) return new Uint8Array(data);
    if (ArrayBuffer.isView(data)) return new Uint8Array(data.buffer, data.byteOffset, data.byteLength);
    return __encode(String(data));
}

class TextEncoder {
    get encoding() { return 'utf-8'; }
    encode(text = '') { return __encode(String(text)); }
}

class TextDecoder {
    constructor(encoding = 'utf-8') { this.encoding = String(encoding).toLowerCase(); }
    decode(data) { return __decode(__octets(data), this.encoding); }
}

class DOMException extends Error {
    constructor(message = '', name = 'Error') { super(message); this.name = name; }
}

class EventTarget {
    addEventListener(kind, listener) { ((this.listeners ??= {})[kind] ??= []).push(listener); }
    removeEventListener(kind, listener) {
        if (this.listeners?.[kind]) this.listeners[kind] = this.listeners[kind].filter(known => known !== listener);
    }
    dispatchEvent(event) {
        event.target = this;
        this['on' + event.type]?.(event);
        for (const listener of this.listeners?.[event.type]?.slice() || []) (listener.handleEvent || listener).call(this, event);
        return true;
    }
}

class AbortSignal extends EventTarget {
    aborted = false;
    reason = undefined;
    throwIfAborted() { if (this.aborted) throw this.reason; }
    static abort(reason) { const own = new AbortController(); own.abort(reason); return own.signal; }
    static timeout(wait) {
        const own = new AbortController();
        setTimeout(() => own.abort(new DOMException('The operation timed out.', 'TimeoutError')), wait);
        return own.signal;
    }
    static any(signals) {
        const own = new AbortController();
        for (const signal of signals) {
            if (signal.aborted) own.abort(signal.reason);
            else signal.addEventListener('abort', () => own.abort(signal.reason));
        }
        return own.signal;
    }
}

class AbortController {
    signal = new AbortSignal();
    abort(reason = new DOMException('Aborted', 'AbortError')) {
        if (this.signal.aborted) return;
        this.signal.aborted = true;
        this.signal.reason = reason;
        this.signal.dispatchEvent({ type: 'abort' });
    }
}

class Blob {
    constructor(parts = [], options) {
        const pieces = parts.map(__octets);
        this.octets = new Uint8Array(pieces.reduce((sum, piece) => sum + piece.length, 0));
        pieces.reduce((at, piece) => { this.octets.set(piece, at); return at + piece.length; }, 0);
        this.type = options?.type || '';
    }
    get size() { return this.octets.length; }
    async text() { return __decode(this.octets, 'utf-8'); }
    async arrayBuffer() { return this.octets.slice().buffer; }
    slice(start, end, type) { return new Blob([this.octets.slice(start, end)], { type }); }
}

class FileReader extends EventTarget {
    result = null; error = null; readyState = 0;
    #finish(read) {
        queueMicrotask(() => {
            try { this.result = read(); } catch (error) { this.error = error; }
            this.readyState = 2;
            this.dispatchEvent({ type: this.error ? 'error' : 'load' });
            this.dispatchEvent({ type: 'loadend' });
        });
    }
    readAsText(blob, encoding = 'utf-8') { this.#finish(() => __decode(blob.octets, String(encoding))); }
    readAsArrayBuffer(blob) { this.#finish(() => blob.octets.slice().buffer); }
    readAsDataURL(blob) {
        this.#finish(() => 'data:' + (blob.type || 'application/octet-stream') + ';base64,' + btoa(__decode(blob.octets, 'binary')));
    }
}

// The engine alone sorts capitals before the rest of the alphabet.
String.prototype.localeCompare = function (other) { return __compare(String(this), String(other)); };

// The engine has no locale data. A fixed zone also keeps where the member lives private.
var Intl = (function () {
    // Programs call the formats with or without `new`.
    const format = make => function () { return make(); };
    return {
        DateTimeFormat: format(() => ({
            resolvedOptions: () => ({ locale: 'en-US', timeZone: 'UTC' }),
            format: (date = new Date()) => new Date(date).toLocaleDateString()
        })),
        NumberFormat: format(() => ({ format: number => String(number).replace(/\B(?=(\d{3})+(?!\d))/g, ',') })),
        Collator: format(() => ({ compare: (a, b) => String(a).localeCompare(String(b)) }))
    };
})();
