// Réglages iOS ajoutés après « npx cap add ios » : son en arrière-plan,
// alarmes (AlarmKit), flux radio en http, version minimale.
import { readFileSync, writeFileSync } from 'node:fs';
import { join, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';

const app = join(dirname(fileURLToPath(import.meta.url)), '..');
const plistPath = join(app, 'ios', 'App', 'App', 'Info.plist');
let plist = readFileSync(plistPath, 'utf8');

const add = (key, xml) => {
  if (plist.includes(`<key>${key}</key>`)) return;
  plist = plist.replace(/<\/dict>\s*<\/plist>\s*$/, `\t<key>${key}</key>\n\t${xml}\n</dict>\n</plist>\n`);
};
add('UIBackgroundModes', '<array>\n\t\t<string>audio</string>\n\t</array>');
add('NSAlarmKitUsageDescription', '<string>Radio Réveil a besoin des alarmes pour vous réveiller, même téléphone verrouillé ou en silencieux.</string>');
add('NSAppTransportSecurity', '<dict>\n\t\t<key>NSAllowsArbitraryLoadsForMedia</key>\n\t\t<true/>\n\t\t<key>NSAllowsArbitraryLoadsInWebContent</key>\n\t\t<true/>\n\t</dict>');
add('ITSAppUsesNonExemptEncryption', '<false/>');
writeFileSync(plistPath, plist);
console.log('Info.plist mis à jour');
