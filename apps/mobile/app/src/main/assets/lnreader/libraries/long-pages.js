// Hands cheerio the long pages already read, as the tree its own parser makes of them: see LongPage.kt.
globalThis.__realCheerio = (cheerio => {
    if (typeof __readPage !== 'function') return cheerio;
    // The parser of cheerio takes about a tenth of a second for so many characters, and a phone is slower still.
    const LONG = 100000;
    const HTML = 'http://www.w3.org/1999/xhtml';
    const sample = cheerio.load('<!doctype html><!-- --><p>.</p>').root()[0];
    const [doctype, comment, html] = sample.children, Text = html.children[1].children[0].children[0].constructor;
    const Page = sample.constructor, Element = html.constructor;
    const Doctype = doctype.constructor, Comment = comment.constructor;

    function treeOf(text) {
        const list = JSON.parse(__readPage(text));
        let at = 0;
        function fill(parent, count) {
            const nodes = parent.children;
            let before = null;
            for (let index = 0; index < count; index++) {
                const node = read();
                node.parent = parent;
                if (before) {
                    before.next = node;
                    node.prev = before;
                }
                nodes.push(before = node);
            }
            return parent;
        }
        function read() {
            let kind = list[at++], namespace = HTML, holds = false;
            if (kind === 1) return new Text(list[at++]);
            if (kind === 2) return new Comment(list[at++]);
            if (kind === 3) return doctypeOf(list[at++], list[at++], list[at++]);
            if (kind === 4) {
                namespace = list[at++];
                kind = list[at++];
            }
            if (kind === 5) {
                holds = true;
                kind = list[at++];
            }
            const element = new Element(kind, list[at++], []);
            element.namespace = namespace;
            const count = list[at++];
            if (!holds) return fill(element, count);
            const content = fill(new Page([]), count);
            content.parent = element;
            element.children.push(content);
            return element;
        }
        const page = new Page([]);
        page['x-mode'] = 'no-quirks';
        return fill(page, list[at++]);
    }

    function doctypeOf(name, publicId, systemId) {
        const ids = publicId ? ` PUBLIC "${publicId}"` + (systemId ? ` "${systemId}"` : '') : systemId ? ` SYSTEM "${systemId}"` : '';
        const node = new Doctype('!doctype', '!DOCTYPE ' + name + ids);
        node['x-name'] = name;
        node['x-publicId'] = publicId;
        node['x-systemId'] = systemId;
        return node;
    }

    // A page read with options of its own, or a piece of a page, is left to cheerio.
    const isOurs = (content, options, isDocument) => typeof content === 'string' && content.length > LONG
        && !options && isDocument !== false && !/noframes/i.test(content);

    return {
        ...cheerio,
        load: (content, options, isDocument) =>
            cheerio.load(isOurs(content, options, isDocument) ? treeOf(content) : content, options, isDocument)
    };
})(globalThis.__realCheerio);
