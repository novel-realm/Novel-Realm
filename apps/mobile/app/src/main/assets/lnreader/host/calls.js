// The calls of the app to a program. Only JSON leaves it, with the types the app reads whatever the program put there.
var __plain = value => value == null ? undefined : String(value);
var __count = value => Number.isFinite(Number(value)) ? Math.max(0, Math.floor(Number(value))) : 0;

var __spans = { sec: 1e3, min: 6e4, hour: 36e5, hr: 36e5, day: 864e5, week: 6048e5, month: 2592e6, year: 31536e6 };
var __known = new Map();

// The app sorts by date where LNReader only shows the text, so the date of a chapter becomes a time when it is one.
function __moment(value) {
    if (value == null || value === '') return 0;
    if (value instanceof Date) return value.getTime() || 0;
    if (typeof value === 'number') return Math.floor(value) || 0;
    const text = String(value).trim(), kept = __known.get(text);
    if (kept !== undefined) return kept;
    let time = Date.parse(text.replace(/(\d)(st|nd|rd|th)\b/gi, '$1'));
    if (isNaN(time)) {
        const ago = text.match(/^(\d+|an?)\s*(sec|min|hour|hr|day|week|month|year)\w*\s+ago$/i);
        const day = text.match(/^(\d{1,2})[/.](\d{1,2})[/.](\d{4})$/);
        if (ago) time = Date.now() - (Number(ago[1]) || 1) * __spans[ago[2].toLowerCase()];
        else if (day) time = Date.UTC(day[3], day[2] - 1, day[1]);
    }
    time = Math.floor(time) || 0;
    __known.set(text, time);
    return time;
}

// Where the site shows a path, when it is not simply the path after the address of the site.
function __page(path, novel) {
    const plugin = globalThis.sourcePlugin;
    if (!plugin.resolveUrl || __isUrlAbsolute(path)) return undefined;
    try {
        const page = plugin.resolveUrl(path, novel);
        return typeof page === 'string' && page !== plugin.site + path ? page : undefined;
    } catch {
        return undefined;
    }
}

function __row(novel) {
    if (!novel?.path && novel?.path !== 0) return [];
    const path = String(novel.path);
    return [{ name: __plain(novel.name), path, page: __page(path, true), cover: __plain(novel.cover) }];
}

function __chapter(chapter) {
    if (!chapter?.path && chapter?.path !== 0) return [];
    const path = String(chapter.path), number = parseFloat(chapter.chapterNumber), credit = chapter.scanlator;
    return [{
        name: __plain(chapter.name) ?? '', path, page: __page(path, false), date: __moment(chapter.releaseTime),
        number: Number.isFinite(number) ? number : undefined,
        scanlators: credit == null || credit === '' ? [] : [].concat(credit).map(String)
    }];
}

// The answer of a call, and whether it holds nothing: a program often hides so the refusal of its site.
var __answers = {
    novels(list) {
        const rows = (list || []).flatMap(__row);
        return [JSON.stringify(rows), !rows.length];
    },
    // The oldest chapter comes first in LNReader, the newest in the app.
    book(book, path) {
        const { genres, ...given } = book || {}, chapters = (given.chapters || []).flatMap(__chapter).reverse();
        const total = __count(given.totalPages);
        return [JSON.stringify({
            name: __plain(given.name), path, page: __page(path, true), cover: __plain(given.cover),
            summary: __plain(given.summary), author: __plain(given.author), artist: __plain(given.artist),
            genres: Array.isArray(genres) ? genres.join(',') : __plain(genres), status: __plain(given.status),
            totalPages: total, chapters
        }), !chapters.length && !total];
    },
    text(text) {
        const body = String(text ?? '');
        return [body, !body.trim()];
    },
    // What the app keeps of a program, not to run it again before it is read.
    facts(plugin) {
        return [JSON.stringify({
            id: __plain(plugin.id), site: __plain(plugin.site),
            imageHeaders: Object.fromEntries(new Headers(plugin.imageRequestInit?.headers)),
            filters: plugin.filters, settings: plugin.pluginSettings, hasPages: typeof plugin.parsePage === 'function'
        }), false];
    }
};

// A filter goes back to its program as LNReader hands it, its type and its value: those the member set, else its own.
function __filters(declared, chosen) {
    if (!chosen) return declared;
    return Object.fromEntries(Object.entries(declared || {}).map(([key, filter]) =>
        [key, { type: filter.type, value: key in chosen ? chosen[key] : filter.value }]));
}

async function __invoke(operation, path, page, chosen) {
    const plugin = globalThis.sourcePlugin;
    if (!plugin) throw new Error('The file of the extension exports no source');
    switch (operation) {
        case 'facts': return __answers.facts(plugin);
        case 'popular': case 'latest': return __answers.novels(await plugin.popularNovels(page, {
            showLatestNovels: operation === 'latest', filters: __filters(plugin.filters, chosen)
        }));
        case 'search': return __answers.novels(await plugin.searchNovels(path, page));
        case 'novel': return __answers.book(await plugin.parseNovel(path), path);
        case 'page': return __answers.book(await plugin.parsePage(path, String(page)), path);
        case 'chapter': return __answers.text(await plugin.parseChapter(path));
        default: throw new Error('Unknown operation ' + operation);
    }
}

// An error the engine raised, as on a page without what the program looks for, says less than the refusal of the site.
var __raised = [TypeError, SyntaxError, ReferenceError, RangeError];

function __run(operation, path, page, chosen) {
    // A relative date such as "one hour ago" belongs to this call alone.
    __known.clear();
    __formBoundary = undefined;
    __invoke(operation, path, page, chosen).then(
        ([data, empty]) => __answer(data, empty),
        error => __failed(String(error?.message ?? error), __raised.some(kind => error instanceof kind))
    );
}
