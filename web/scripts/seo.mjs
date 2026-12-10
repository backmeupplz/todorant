// What makes each language of each page its own indexable address (run by vite.config.ts after the build): a copy of
// the shell with the language's title, description, share card, canonical, og:locale and the full hreflang set,
// plus sitemap.xml with the alternates and llms.txt with the translations
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname } from 'node:path'
import { ENGLISH_ONLY, FILES, LANGS, ORIGIN, TOOLS, TRANSLATED_FILES, folder, site, translated, urlOf } from './pages.mjs'

const attr = (v) => v.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/"/g, '&quot;')
const text = (v) => v.replace(/&/g, '&amp;').replace(/</g, '&lt;')
const meta = (html, key, value) => html.replace(new RegExp(`(<meta (?:name|property)="${key}" content=")[^"]*"`), (_, head) => `${head}${attr(value)}"`)
/** The share card of a page: the English landing's is a picture (og.png), every other one is drawn from the page's words */
const imageOf = (code, file) => `${ORIGIN}/img/${code === 'en' ? (file === 'home' ? 'og.png' : `og-${file}.jpg`) : `og-${folder(code)}-${file}.jpg`}`
const alternates = (file) => [
  ...translated().map((code) => `<link rel="alternate" hreflang="${code}" href="${urlOf(code, file)}">`),
  `<link rel="alternate" hreflang="x-default" href="${urlOf('en', file)}">`,
].join('\n    ')

/** The shell as the page `file` ('home' or one of FILES) in language `code` */
function page(shell, code, file) {
  const s = site(code)
  const m = s.meta[file]
  const home = file === 'home'
  const url = urlOf(code, file)
  const image = imageOf(code, file)
  const [, locale, dir] = LANGS[code]
  const imageAlt = home ? m.ogAlt : m.alt
  const title = home ? m.ogTitle : m.title
  const description = home ? m.ogDescription : m.description
  let html = shell
    .replace('<html lang="en">', `<html lang="${code}" dir="${dir}">`)
    .replace(/<title>[^<]*<\/title>/, `<title>${text(m.title)}</title>`)
    .replace(/(<link rel="canonical" href=")[^"]*"/, `$1${url}"`)
  for (const [key, value] of [['description', m.description], ['og:url', url], ['og:title', title], ['og:description', description], ['og:image', image],
    ['og:image:type', image.endsWith('.png') ? 'image/png' : 'image/jpeg'], ['og:image:alt', imageAlt], ['twitter:title', title], ['twitter:description', description],
    ['twitter:image', image], ['twitter:image:alt', imageAlt]]) html = meta(html, key, value)
  // og:locale and its alternates, then the hreflang set (omitted on English-only legal pages)
  if (ENGLISH_ONLY.has(file)) {
    html = html.replace(/(<meta property="og:site_name"[^>]*>)/, `$1\n    <meta property="og:locale" content="${locale}">`)
  } else {
    const locales = translated().filter((c) => c !== code).map((c) => `<meta property="og:locale:alternate" content="${LANGS[c][1]}">`)
    html = html.replace(/(<meta property="og:site_name"[^>]*>)/, `$1\n    <meta property="og:locale" content="${locale}">\n    ${locales.join('\n    ')}`)
    html = html.replace(/(<link rel="canonical"[^>]*>)/, `$1\n    ${alternates(file)}`)
  }
  // The structured data says what the page says, in its language
  html = html.replace(/(<script type="application\/ld\+json">)([\s\S]*?)(<\/script>)/, (_, open, json, close) => {
    const ld = JSON.parse(json)
    Object.assign(ld, { description: s.meta.home.ogDescription, inLanguage: code, url: urlOf(code, 'home'), image: imageOf(code, 'home') })
    let out = `${open}\n    ${JSON.stringify(ld, null, 1).replace(/\n/g, '\n    ')}\n    ${close}`
    if (code === 'en' && file === 'how-it-works') {
      const faq = {
        '@context': 'https://schema.org',
        '@type': 'FAQPage',
        mainEntity: [
          {
            '@type': 'Question',
            name: 'Which todo app is built around eating the frog?',
            acceptedAnswer: {
              '@type': 'Answer',
              text: 'Todorant is built around eating the frog: any task marked as a frog sorts to the top of its day, cannot be skipped, and shows first on the single-task Current screen. Tasks you reschedule twice after they become overdue turn into frogs automatically.',
            },
          },
          {
            '@type': 'Question',
            name: 'How does Todorant stop procrastination?',
            acceptedAnswer: {
              '@type': 'Answer',
              text: 'Todorant removes choice overload by showing one task at a time, hiding the Current tab whenever overdue tasks need to be rescheduled in Planning, turning twice-postponed tasks into unskippable frogs, and forcing a subtask breakdown after three overdue moves.',
            },
          },
          {
            '@type': 'Question',
            name: 'Is Todorant free and open source?',
            acceptedAnswer: {
              '@type': 'Answer',
              text: 'Yes. Todorant is free with no ads or paid tiers on todorant.com, iOS and Android, and the full web, mobile and backend source code is published under the Mozilla Public License 2.0 so you can inspect it or self-host your own server.',
            },
          },
          {
            '@type': 'Question',
            name: 'Can I use Todorant without an account or on my own server?',
            acceptedAnswer: {
              '@type': 'Answer',
              text: 'Yes. The Android and iOS apps work offline without an account, and if you want sync on your own infrastructure, you can run the official Docker Compose setup and point the mobile apps at your server under Settings -> Server.',
            },
          },
        ],
      }
      out += `\n    ${open}\n    ${JSON.stringify(faq, null, 1).replace(/\n/g, '\n    ')}\n    ${close}`
    }
    return out
  })
  return html
}

export function buildPages(dist) {
  const shell = readFileSync(`${dist}/index.html`, 'utf8')
  const write = (path, html) => (mkdirSync(dirname(path), { recursive: true }), writeFileSync(path, html))
  for (const code of translated()) {
    const dir = code === 'en' ? dist : `${dist}/${folder(code)}`
    write(`${dir}/index.html`, page(shell, code, 'home'))
    for (const file of code === 'en' ? FILES : TRANSLATED_FILES) write(`${dir}/${file}.html`, page(shell, code, file))
  }
  // sitemap.xml: translated pages with alternates, plus English-only legal pages with no alternates (delete-account stays out)
  const urls = ['home', ...TRANSLATED_FILES.filter((f) => f !== 'delete-account')].flatMap((file) =>
    translated().map((code) => `  <url>\n    <loc>${urlOf(code, file)}</loc>\n${[...translated().map((c) => [c, urlOf(c, file)]), ['x-default', urlOf('en', file)]]
      .map(([hreflang, href]) => `    <xhtml:link rel="alternate" hreflang="${hreflang}" href="${href}"/>`).join('\n')}\n  </url>`))
  urls.push(...[...ENGLISH_ONLY].map((file) => `  <url>\n    <loc>${urlOf('en', file)}</loc>\n  </url>`))
  // Tools are static pages (public/tools/<name>/index.html, and public/<lang>/tools/<name>/index.html for each language), each with its alternates
  const toolUrl = (code, tool) => `${ORIGIN}/${folder(code) && folder(code) + '/'}tools/${tool}/`
  urls.push(...TOOLS.flatMap((tool) => translated().map((code) => `  <url>\n    <loc>${toolUrl(code, tool)}</loc>\n${[...translated().map((c) => [c, toolUrl(c, tool)]), ['x-default', toolUrl('en', tool)]]
    .map(([hreflang, href]) => `    <xhtml:link rel="alternate" hreflang="${hreflang}" href="${href}"/>`).join('\n')}\n  </url>`)))
  write(`${dist}/sitemap.xml`, `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">\n${urls.join('\n')}\n</urlset>\n`)
  // llms.txt: the English file, then every translation
  const others = translated().filter((c) => c !== 'en')
  const lines = others.map((code) => {
    const m = site(code).meta
    const tools = TOOLS.map((tool) => `[${/<title>([^<]*)<\/title>/.exec(readFileSync(`public/${folder(code)}/tools/${tool}/index.html`, 'utf8'))[1]}](${toolUrl(code, tool)})`)
    return `- [${LANGS[code][0]}](${urlOf(code, 'home')}): ${[...TRANSLATED_FILES.map((f) => `[${m[f].card ?? m[f].title}](${urlOf(code, f)})`), ...tools].join(', ')}`
  })
  write(`${dist}/llms.txt`, `${readFileSync('public/llms.txt', 'utf8').trimEnd()}\n\n## Translations\n\nThe landing page, the explanation of how Todorant works, the account deletion page and the Eisenhower matrix tool in each language of the apps. The privacy policy and terms of use are in English only.\n\n${lines.join('\n')}\n`)
}

