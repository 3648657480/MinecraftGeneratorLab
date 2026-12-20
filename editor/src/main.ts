import { app, BrowserWindow, dialog, ipcMain } from 'electron';
import { promises as fs } from 'node:fs';
import path from 'node:path';
import { CoreBridge, type Instance, type PreviewView } from './core';
import { publishLibraryPackage, validateH1VersionDirectory } from './publish';

const rootDir = app.isPackaged
  ? process.resourcesPath
  : path.resolve(__dirname, '..', '..');
const bridge = new CoreBridge(rootDir);
let mainWindow: BrowserWindow | null = null;

function createWindow(): BrowserWindow {
  const window = new BrowserWindow({
    width: 1440,
    height: 960,
    minWidth: 1100,
    minHeight: 720,
    title: 'GeneratorLab — H1',
    backgroundColor: '#0b1020',
    show: false,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false,
    },
  });
  window.once('ready-to-show', () => window.show());
  window.loadFile(path.join(__dirname, 'renderer', 'index.html'));
  return window;
}

function registerIpc(): void {
  ipcMain.handle('glab:info', () => ({
    name: 'GeneratorLab',
    version: '0.1.0',
    rootDir,
    core: 'generatorlab-core',
  }));

  ipcMain.handle('glab:templates', () => bridge.templates());
  ipcMain.handle('glab:presets', () => bridge.presets());
  ipcMain.handle('glab:preview', (_event, instance: Instance, view: PreviewView) =>
    bridge.preview(instance, view));
  ipcMain.handle('glab:compile', async (_event, instance: Instance) => {
    const result = await bridge.compile(instance);
    try {
      return { manifest: result.manifest };
    } finally {
      await fs.rm(path.dirname(result.outDir), { recursive: true, force: true });
    }
  });

  ipcMain.handle('glab:materialize', (_event, input: unknown) => bridge.materialize(input));

  ipcMain.handle('glab:export-mod', async (_event, project: { id?: string }) => {
    const libs = path.join(rootDir, 'generatorlab-standalone', 'build', 'libs');
    const names = (await fs.readdir(libs)).filter((name) => /^generatorlab-standalone-.*\.jar$/.test(name));
    if (names.length === 0) {
      throw new Error('内嵌 runtime 不存在：先构建 :generatorlab-standalone:build');
    }
    const runtimeJar = path.join(libs, names.sort().reverse()[0]);
    const result = await dialog.showSaveDialog(mainWindow!, {
      title: '导出独立 GeneratorLab 模组（Minecraft 26.3 · Fabric）',
      defaultPath: (project.id ?? 'generator') + '-generatorlab-mc26.3.jar',
      filters: [{ name: 'Fabric mod', extensions: ['jar'] }],
    });
    if (result.canceled || !result.filePath) {
      return { canceled: true };
    }
    const stdout = await bridge.exportMod(project, runtimeJar, result.filePath);
    return { canceled: false, filePath: result.filePath, stdout };
  });

  ipcMain.handle('glab:example', async (_event, which: string) => {
    const files: Record<string, string> = {
      graph: 'author_starter.graph.json',
      java: 'author_starter.generator.json',
    };
    const name = files[which];
    if (!name) {
      throw new Error('unknown example: ' + which);
    }
    return JSON.parse(await fs.readFile(path.join(rootDir, 'editor', 'presets', name), 'utf8'));
  });

  ipcMain.handle('glab:save-instance', async (_event, instance: Instance, filePath: string | null) => {
    let target = filePath;
    if (!target) {
      const result = await dialog.showSaveDialog(mainWindow!, {
        title: '保存生成器实例',
        defaultPath: instance.id + '.glab.json',
        filters: [{ name: 'GeneratorLab instance', extensions: ['json'] }],
      });
      if (result.canceled || !result.filePath) {
        return { canceled: true };
      }
      target = result.filePath;
    }
    await fs.writeFile(target, JSON.stringify(instance, null, 2) + '\n', 'utf8');
    return { canceled: false, filePath: target };
  });

  ipcMain.handle('glab:open-instance', async () => {
    const result = await dialog.showOpenDialog(mainWindow!, {
      title: '打开生成器实例',
      properties: ['openFile'],
      filters: [{ name: 'GeneratorLab instance', extensions: ['json'] }],
    });
    if (result.canceled || result.filePaths.length === 0) {
      return { canceled: true };
    }
    const filePath = result.filePaths[0];
    const instance = JSON.parse(await fs.readFile(filePath, 'utf8')) as Instance;
    if (instance.schema !== 'generatorlab.instance/1') {
      throw new Error('不是 generatorlab.instance/1 实例文件：' + filePath);
    }
    return { canceled: false, filePath, instance };
  });

  ipcMain.handle('glab:save-instances', async (_event, instances: Instance[]) => {
    const picked = await dialog.showOpenDialog(mainWindow!, {
      title: '选择成对实例的保存目录（exact 与 portable 两份 JSON）',
      properties: ['openDirectory', 'createDirectory'],
    });
    if (picked.canceled || picked.filePaths.length === 0) {
      return { canceled: true };
    }
    const filePaths: string[] = [];
    for (const instance of instances) {
      const target = path.join(picked.filePaths[0], instance.id + '.glab.json');
      await fs.writeFile(target, JSON.stringify(instance, null, 2) + '\n', 'utf8');
      filePaths.push(target);
    }
    return { canceled: false, filePaths };
  });

  ipcMain.handle('glab:install-library', async (_event, instance: Instance) => {
    const picked = await dialog.showOpenDialog(mainWindow!, {
      title: '选择 H1 的 Minecraft 版本目录（versions/<版本>，包含版本 jar/json）',
      properties: ['openDirectory'],
    });
    if (picked.canceled || picked.filePaths.length === 0) {
      return { canceled: true };
    }
    const versionDir = picked.filePaths[0];
    await validateH1VersionDirectory(versionDir);
    const result = await bridge.compile(instance);
    try {
      const manifest = result.manifest;
      if (!/^[a-z][a-z0-9_]{1,31}$/.test(manifest.id)) {
        throw new Error('生成器 id 非法：' + manifest.id);
      }
      if (!/^[0-9a-f]{64}$/.test(manifest.bundleHash)) {
        throw new Error('bundleHash 非法：' + manifest.bundleHash);
      }
      const published = await publishLibraryPackage(versionDir, result.outDir, manifest);
      return {
        canceled: false,
        versionDir,
        worldDir: versionDir,
        packageDir: published.packageDir,
        id: manifest.id,
        documentHash: manifest.documentHash,
        bundleHash: manifest.bundleHash,
      };
    } finally {
      await fs.rm(path.dirname(result.outDir), { recursive: true, force: true });
    }
  });
}

function upsertProperty(text: string, key: string, value: string): string {
  const lines = text.split(/\r?\n/);
  let replaced = false;
  for (let i = 0; i < lines.length; i++) {
    if (lines[i].startsWith(key + '=')) {
      lines[i] = key + '=' + value;
      replaced = true;
    }
  }
  if (!replaced) {
    const last = lines.length > 0 && lines[lines.length - 1] === '' ? lines.length - 1 : lines.length;
    lines.splice(last, 0, key + '=' + value);
  }
  return lines.join('\n');
}

async function runSmoke(window: BrowserWindow): Promise<void> {
  const outDir = path.join(rootDir, 'build', 'generatorlab', 'm4');
  const m3Dir = path.join(rootDir, 'build', 'generatorlab', 'm3');
  await fs.mkdir(outDir, { recursive: true });
  await fs.mkdir(m3Dir, { recursive: true });
  const js = (code: string) => window.webContents.executeJavaScript(code);
  const sleep = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));
  const waitUntil = async (expression: string, timeoutMs = 60000): Promise<void> => {
    const deadline = Date.now() + timeoutMs;
    while (Date.now() < deadline) {
      if (await js(expression)) {
        return;
      }
      await sleep(500);
    }
    throw new Error('timed out waiting for: ' + expression);
  };
  const capture = async (file: string): Promise<void> => {
    await sleep(350);
    const image = await window.webContents.capturePage();
    await fs.writeFile(path.join(outDir, file), image.toPNG());
  };
  try {
    await waitUntil('document.getElementById("status")?.textContent.includes("预览就绪")');
    await sleep(400);
    const tuneImage = await window.webContents.capturePage();
    await fs.writeFile(path.join(m3Dir, 'editor-smoke.png'), tuneImage.toPNG());
    const info = await js(
      '({title:document.title, status:document.getElementById("status")?.textContent,'
      + ' tab:document.querySelector(".tab.active")?.textContent,'
      + ' sidebar:[...document.querySelectorAll("#side-list button")].map(b=>b.textContent),'
      + ' params:[...document.querySelectorAll(".param")].length})');
    await fs.writeFile(path.join(m3Dir, 'editor-smoke.json'),
      JSON.stringify(info, null, 2) + '\n', 'utf8');
    await js('document.querySelector(\'.tab[data-tab="template"]\').click()');
    await waitUntil('document.querySelectorAll("#side-list .side-item").length === 3');
    const templateControls = await js(
      '[...document.querySelectorAll("#side-list .side-item")].map(c=>({title:c.querySelector(".name")?.textContent,'
      + ' buttons:[...c.querySelectorAll("button")].map(b=>b.textContent)}))');
    await js('(()=>{const card=[...document.querySelectorAll("#side-list .side-item")]'
      + '.find(c=>c.textContent.includes("heightfield.fbm")); const b=[...card.querySelectorAll("button")]'
      + '.find(b=>b.textContent.startsWith("Exact")); b.click(); return true;})()');
    await waitUntil('document.getElementById("inst-template")?.textContent.includes("exact")');
    await waitUntil('document.getElementById("status")?.textContent.includes("预览就绪")', 120000);
    const exactBefore = await js(
      '({status:document.getElementById("status")?.textContent, template:document.getElementById("inst-template")?.textContent,'
      + ' precisionInput:document.querySelector("#view-controls input[inputmode=numeric]")?.value})');
    await js('(()=>{const x=document.querySelectorAll("#view-controls input")[1]; x.value="10000000000000000";'
      + ' x.dispatchEvent(new Event("input",{bubbles:true})); return x.value;})()');
    await sleep(700);
    await waitUntil('document.getElementById("status")?.textContent.includes("正在计算预览")', 10000);
    await waitUntil('document.getElementById("status")?.textContent.includes("预览就绪")', 120000);
    await sleep(300);
    await capture('editor-v2-exact-bigint.png');
    const exactBig = await js(
      '({status:document.getElementById("status")?.textContent, template:document.getElementById("inst-template")?.textContent,'
      + ' xOrigin:document.querySelectorAll("#view-controls input")[1]?.value})');
    await js('(()=>{const s=document.querySelectorAll("#view-controls input")[0]; s.value="9007199254740993";'
      + ' s.dispatchEvent(new Event("input",{bubbles:true})); return s.value;})()');
    await sleep(700);
    await waitUntil('document.getElementById("status")?.classList.contains("busy")', 10000);
    await waitUntil('!document.getElementById("status")?.classList.contains("busy")', 120000);
    const bigSeed = await js(
      '({status:document.getElementById("status")?.textContent, seed:document.querySelectorAll("#view-controls input")[0]?.value})');
    await fs.writeFile(path.join(outDir, 'editor-v2-precision-bigint.json'),
      JSON.stringify({templateControls, exactBefore, exactBig, bigSeed}, null, 2) + '\n', 'utf8');
    await js('document.querySelector(\'.tab[data-tab="author"]\').click()');
    await waitUntil('document.getElementById("author-preview-meta")?.textContent.includes("预览就绪")');
    await sleep(400);
    await capture('editor-author-graph.png');
    const graphInfo = await js(
      '({status:document.getElementById("status")?.textContent,'
      + ' nodes:document.querySelectorAll(".gnode").length,'
      + ' edges:document.querySelectorAll("#graph-edges path").length,'
      + ' palette:document.querySelectorAll("#graph-palette button").length,'
      + ' meta:document.getElementById("author-preview-meta")?.textContent,'
      + ' inspector:document.getElementById("graph-inspector")?.textContent})');
    await fs.writeFile(path.join(outDir, 'editor-author-graph.json'),
      JSON.stringify(graphInfo, null, 2) + '\n', 'utf8');
    await js('document.getElementById("author-mode-java").click()');
    await waitUntil('!document.getElementById("java-warning").classList.contains("hidden")', 5000);
    await capture('editor-java-warning.png');
    const warningInfo = await js(
      '({visible:!document.getElementById("java-warning").classList.contains("hidden"),'
      + ' text:document.querySelector("#java-warning .modal")?.innerText.slice(0,500),'
      + ' ackDisabled:document.getElementById("java-warning-ok").disabled})');
    await fs.writeFile(path.join(outDir, 'editor-java-warning.json'),
      JSON.stringify(warningInfo, null, 2) + '\n', 'utf8');
    await js('(()=>{const c=document.getElementById("java-warning-check");'
      + ' c.checked=true; c.dispatchEvent(new Event("change"));'
      + ' document.getElementById("java-warning-ok").click(); return true;})()');
    await waitUntil('document.getElementById("java-diagnostics")?.textContent.includes("编译成功")');
    await sleep(400);
    await capture('editor-author-java.png');
    const javaInfo = await js(
      '({status:document.getElementById("status")?.textContent,'
      + ' mode:document.getElementById("author-mode-java")?.className,'
      + ' sourceChars:document.getElementById("java-source")?.value.length,'
      + ' diagnostics:document.getElementById("java-diagnostics")?.textContent,'
      + ' meta:document.getElementById("author-preview-meta")?.textContent})');
    await fs.writeFile(path.join(outDir, 'editor-author-java.json'),
      JSON.stringify(javaInfo, null, 2) + '\n', 'utf8');
    const summary = { tune: info, graph: graphInfo, warning: warningInfo, java: javaInfo };
    await fs.writeFile(path.join(outDir, 'editor-author-smoke.json'),
      JSON.stringify(summary, null, 2) + '\n', 'utf8');
    console.log('SMOKE', JSON.stringify(summary));
  } catch (error) {
    console.error('SMOKE FAILED', error);
    await fs.writeFile(path.join(outDir, 'editor-smoke-error.txt'), String(error), 'utf8');
  } finally {
    app.quit();
  }
}

app.whenReady().then(() => {
  registerIpc();
  mainWindow = createWindow();
  if (process.argv.includes('--smoke')) {
    mainWindow.webContents.once('did-finish-load', () => {
      setTimeout(() => {
        if (mainWindow) {
          void runSmoke(mainWindow);
        }
      }, 800);
    });
  }
  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      mainWindow = createWindow();
    }
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    app.quit();
  }
});
