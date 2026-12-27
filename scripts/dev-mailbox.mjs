/**
 * 本地开发邮件收件箱，仅接收并展示 SMTP 邮件，不向外部转发
 * node scripts/dev-mailbox.mjs
 */
import net from 'node:net'
import http from 'node:http'
import fs from 'node:fs'
import path from 'node:path'
import { randomUUID } from 'node:crypto'
import { StringDecoder } from 'node:string_decoder'

const directory = path.resolve('target/dev-mailbox')
fs.mkdirSync(directory, { recursive: true })
const escapeHtml = value => String(value).replace(/[&<>"']/g, char => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char])
function decodeWords(value) {
  return value.replace(/=\?utf-8\?([bq])\?(.+?)\?=/gi, (_, mode, data) => {
    if (mode.toLowerCase() === 'b') return Buffer.from(data, 'base64').toString('utf8')
    return decodeQuoted(data.replace(/_/g, ' '))
  })
}
function decodeQuoted(value) {
  const unfolded = value.replace(/=\r?\n/g, '')
  const bytes = []
  for (let index = 0; index < unfolded.length; index++) {
    if (unfolded[index] === '=' && /^[0-9a-f]{2}$/i.test(unfolded.slice(index + 1, index + 3))) {
      bytes.push(Number.parseInt(unfolded.slice(index + 1, index + 3), 16)); index += 2
    } else {
      bytes.push(...Buffer.from(unfolded[index], 'utf8'))
    }
  }
  return Buffer.from(bytes).toString('utf8')
}
function message(file) {
  const raw = fs.readFileSync(path.join(directory, file), 'utf8')
  const split = raw.indexOf('\r\n\r\n')
  const header = raw.slice(0, split).replace(/\r\n[ \t]+/g, ' ')
  const field = key => decodeWords(header.match(new RegExp('^' + key + ':\\s*(.*)$', 'im'))?.[1] ?? '')
  let text = raw.slice(split + 4)
  if (/Content-Transfer-Encoding:\s*base64/i.test(header)) text = Buffer.from(text.replace(/\s/g, ''), 'base64').toString('utf8')
  if (/Content-Transfer-Encoding:\s*quoted-printable/i.test(header)) text = decodeQuoted(text)
  return { id: file.slice(0, -4), from: field('From'), to: field('To'), subject: field('Subject'), date: field('Date'), text }
}
const smtp = net.createServer(socket => {
  socket.setTimeout(60000, () => socket.destroy())
  socket.write('220 localhost Local development mailbox\r\n')
  let buffer = '', data = [], receiving = false, size = 0
  const decoder = new StringDecoder('utf8')
  socket.on('error', () => {})
  socket.on('data', chunk => {
    buffer += decoder.write(chunk)
    let end
    while ((end = buffer.indexOf('\r\n')) >= 0) {
      const line = buffer.slice(0, end); buffer = buffer.slice(end + 2)
      if (receiving) {
        if (line === '.') {
          fs.writeFileSync(path.join(directory, randomUUID() + '.eml'), data.join('\r\n') + '\r\n', 'utf8')
          receiving = false; data = []; size = 0
          socket.write('250 Message accepted for local inspection\r\n')
        } else {
          size += Buffer.byteLength(line)
          if (size > 10 * 1024 * 1024) { socket.end('552 Message too large\r\n'); return }
          data.push(line.startsWith('..') ? line.slice(1) : line)
        }
      } else if (/^(EHLO|HELO)\b/i.test(line)) socket.write('250-localhost\r\n250 8BITMIME\r\n')
      else if (/^(MAIL FROM:|RCPT TO:|RSET\b|NOOP\b)/i.test(line)) socket.write('250 OK\r\n')
      else if (/^DATA$/i.test(line)) { receiving = true; socket.write('354 End with <CRLF>.<CRLF>\r\n') }
      else if (/^QUIT$/i.test(line)) socket.end('221 Bye\r\n')
      else socket.write('502 Not implemented in local mailbox\r\n')
    }
  })
})
smtp.on('error', error => { process.stderr.write('SMTP service failed: ' + error.code + '\n'); process.exitCode = 1 })
smtp.listen(1025, '127.0.0.1')
const web = http.createServer((request, response) => {
  response.setHeader('Cache-Control', 'no-store')
  response.setHeader('X-Content-Type-Options', 'nosniff')
  const files = fs.readdirSync(directory).filter(file => /^[0-9a-f-]{36}\.eml$/.test(file))
  const messages = files.map(message).sort((a, b) => Date.parse(b.date) - Date.parse(a.date))
  if (request.url === '/api/messages') {
    response.writeHead(200, { 'Content-Type': 'application/json;charset=utf-8' })
    response.end(JSON.stringify(messages)); return
  }
  response.writeHead(200, { 'Content-Type': 'text/html;charset=utf-8' })
  response.end('<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta http-equiv="refresh" content="10"><meta name="viewport" content="width=device-width"><title>拾物商城 · 本地邮件测试收件箱</title><style>body{font:16px system-ui;max-width:1000px;margin:40px auto;padding:0 20px;background:#f3f6f5;color:#183d35}article{background:white;border:1px solid #dce5df;border-radius:16px;padding:24px;margin:20px 0}pre{white-space:pre-wrap;line-height:1.8}small{color:#597168}</style><h1>本地邮件测试收件箱</h1><p>仅本机接收测试邮件，不向外部邮箱发送 · SMTP 127.0.0.1:1025 · 每10秒刷新</p><p>共 ' + messages.length + ' 封邮件</p>' + messages.map(item => '<article><h2>' + escapeHtml(item.subject) + '</h2><small>收件人：' + escapeHtml(item.to) + ' · ' + escapeHtml(item.date) + '</small><pre>' + escapeHtml(item.text) + '</pre></article>').join('') + (messages.length ? '' : '<article>暂无测试邮件，完成发货或退款审核后刷新查看</article>') + '</html>')
})
web.on('error', error => { process.stderr.write('Mailbox web service failed: ' + error.code + '\n'); process.exitCode = 1 })
web.listen(8025, '127.0.0.1', () => process.stdout.write('Local mailbox ready: http://127.0.0.1:8025; SMTP 127.0.0.1:1025\n'))
process.on('SIGTERM', () => { smtp.close(); web.close() })
