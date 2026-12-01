/**
 * Pocket Reo waitlist: saves the website's "Join the waitlist" signups into your Google Sheet.
 *
 * SET UP (once, about 5 minutes):
 *  1. Open your Google Sheet. Its first tab has two columns: Name | Email (row 1 = headings).
 *  2. Extensions -> Apps Script. Delete what is there, paste this whole file, click Save.
 *  3. Deploy -> New deployment -> type "Web app".
 *       Execute as: Me.   Who has access: Anyone.   Click Deploy and allow the permissions it asks for.
 *  4. Copy the "Web app URL" (https://script.google.com/macros/s/.../exec) and put it in
 *     pocket-reo-site/tools/build.py:  "seller": {"waitlistUrl": "<that URL>"}   then run  python3 tools/build.py
 *  5. After any change to this script: Deploy -> Manage deployments -> edit -> Version: New version -> Deploy
 *     (the URL stays the same).
 *
 * WHAT IT WRITES
 *  - Each signup adds one row: Name, Email (the same email is added only once).
 *  - "Join the waitlist" clicks are counted in a second tab named "Stats" (cell B1), created automatically.
 * The sheet stays private: visitors can only add rows through this script, never open or read the sheet.
 */
const STATS = 'Stats';

function doPost(e) {
  const lock = LockService.getScriptLock();
  lock.waitLock(10000);                       // one request at a time, so counts and rows never clash
  try {
    let body = {};
    try { body = JSON.parse((e && e.postData && e.postData.contents) || '{}'); } catch (err) { return json({ok: false, error: 'bad_request'}); }
    const ss = SpreadsheetApp.getActiveSpreadsheet();

    if (body.action === 'click') {
      const st = ss.getSheetByName(STATS) || ss.insertSheet(STATS);
      if (!st.getRange('A1').getValue()) st.getRange('A1').setValue('Waitlist clicks');
      const n = (Number(st.getRange('B1').getValue()) || 0) + 1;
      st.getRange('B1').setValue(n);
      return json({ok: true});
    }

    if (body.action === 'join') {
      if (body.website) return json({ok: true});            // a hidden field only bots fill in: ignore them quietly
      const name = String(body.name || '').trim().slice(0, 80);
      const email = String(body.email || '').trim().slice(0, 120);
      if (!name || !/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(email)) return json({ok: false, error: 'invalid'});
      const sh = ss.getSheets().find(s => s.getName() !== STATS) || ss.getSheets()[0];
      if (sh.getLastRow() === 0) sh.appendRow(['Name', 'Email']);
      const last = sh.getLastRow();
      const known = last > 1 ? sh.getRange(2, 2, last - 1, 1).getValues().map(r => String(r[0]).toLowerCase()) : [];
      if (known.indexOf(email.toLowerCase()) === -1) sh.appendRow([safe(name), safe(email)]);
      return json({ok: true});
    }

    return json({ok: false, error: 'unknown_action'});
  } finally {
    lock.releaseLock();
  }
}

/** Text starting with = + - @ would run as a formula in the sheet: store it as plain text instead. */
function safe(v) { return /^[=+\-@]/.test(v) ? "'" + v : v; }

function json(o) { return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON); }
