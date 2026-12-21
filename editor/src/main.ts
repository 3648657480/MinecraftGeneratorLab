import { VersionManagerSession, checkedPath } from './version-path';
import { app, BrowserWindow, dialog, ipcMain, shell } from 'electron';
import { promises as fs } from 'node:fs';
import path from 'node:path';
import { CoreBridge, type Instance, type PreviewView } from './core';
import { findFarlandsMods, validateFabric263VersionDirectory } from './publish';
import { exportWorldZip, installWorldProfile } from './world-install';
import { validateWorldProfile } from './world';
import {
  deleteVersionGenerator,
  exportGeneratorZip,
  installH1Version,
  installStandaloneVersion,
  listVersionGenerators,
  type InstallArtifacts,
  validateExportPath,
} from './install';

const rootDir = app.isPackaged
  ? process.resourcesPath
  : path.resolve(__dirname, '..', '..');
const bridge = new CoreBridge(rootDir);
let mainWindow: BrowserWindow | null = null;

async function openReadmeAfterInstall(filePath: string): Promise<string | undefined> {
  try {
    const error = await shell.openPath(filePath);
    return error || undefined;
  } catch (error) {
    return error instanceof Error ? error.message : String(error);
  }
}

async function resolveInstallArtifacts(): Promise<InstallArtifacts> {
  const version = (await fs.readFile(path.join(rootDir, 'VERSION'), 'utf8')).trim();
  const pick = async (dir: string, pattern: RegExp, preferred: string, label: string): Promise<string> => {
    let names: string[];
    try {
      names = (await fs.readdir(dir)).filter((name) => pattern.test(name));
    } catch {
      throw new Error('缺少安装产物（' + label + '）：目录不存在 ' + dir);
    }
    if (names.length === 0) {
      throw new Error('缺少安装产物（' + label + '）：' + dir + ' 中没有匹配的 jar');
    }
    if (names.includes(preferred)) {
      return path.join(dir, preferred);
    }
    const stats = await Promise.all(names.map(async (name) => ({
      name, mtime: (await fs.stat(path.join(dir, name))).mtimeMs,
    })));
    stats.sort((a, b) => b.mtime - a.mtime);
    return path.join(dir, stats[0].name);
  };
  return {
    version,
    patcherJar: await pick(path.join(rootDir, 'patcher-cli', 'build', 'libs'),
      /^patcher-cli-.*\.jar$/, `patcher-cli-${version}.jar`, 'H1 patcher-cli'),
    h1ModJar: await pick(path.join(rootDir, 'mod', 'build', 'libs'),
      /^farlands-g1-mod-.*\.jar$/, `farlands-g1-mod-${version}.jar`, 'farlands-g1 mod'),
    runtimeJar: await pick(path.join(rootDir, 'generatorlab-standalone', 'build', 'libs'),
      /^generatorlab-standalone-.*\.jar$/, `generatorlab-standalone-${version}.jar`, 'generatorlab runtime'),
  };
}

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
  ipcMain.handle('glab:world-export', async (event, profile: unknown) => {
    if (event.sender !== mainWindow?.webContents) throw new Error('Invalid WorldProfile window');
    validateWorldProfile(profile);
    const picked = await dialog.showOpenDialog(mainWindow!, {
      title: '选择 Minecraft 26.3 + Fabric Loader 版本目录',
      properties: ['openDirectory'],
    });
    if (picked.canceled || !picked.filePaths[0]) return { canceled: true };
    await validateFabric263VersionDirectory(picked.filePaths[0]);
    const save = await dialog.showSaveDialog(mainWindow!, {
      title: '导出世界数据包 ZIP',
      defaultPath: 'generatorlab-world.zip',
      filters: [{ name: 'ZIP archive', extensions: ['zip'] }],
    });
    if (save.canceled || !save.filePath) return { canceled: true };
    return { canceled: false, ...await exportWorldZip(profile, picked.filePaths[0], save.filePath) };
  });

  ipcMain.handle('glab:world-install', async (event, profile: unknown) => {
    if (event.sender !== mainWindow?.webContents) throw new Error('Invalid WorldProfile window');
    validateWorldProfile(profile);
    const picked = await dialog.showOpenDialog(mainWindow!, {
      title: '退出游戏世界后，选择版本 saves 下的存档目录',
      properties: ['openDirectory'],
    });
    if (picked.canceled || !picked.filePaths[0]) return { canceled: true };
    return { canceled: false, ...await installWorldProfile(profile, picked.filePaths[0]) };
  });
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

  ipcMain.handle('glab:install-generator', async (_event, instance: Instance) => {
    const choice = await dialog.showMessageBox(mainWindow!, {
      type: 'question',
      title: '安装或导出生成器',
      message: '选择生成器的去向',
      detail: 'H1 启动：选择已有的 Minecraft 26.3 + Fabric 0.19.5 版本，Lab 会先备份版本 jar，再就地打 H1 补丁、装 H1 模组和生成器，并写 README。\n'
        + '独立版本：选择未打 H1 的 Minecraft 26.3 + Fabric 0.19.5 版本，只释放独立 runtime 模组与生成器文件。\n'
        + '导出：把生成器包、runtime、H1 模组/补丁器和 README 打成 ZIP，保存到任意合法路径。',
      buttons: ['H1 启动（就地打补丁）', '独立版本（Fabric）', '导出 ZIP 压缩包…', '取消'],
      defaultId: 0,
      cancelId: 3,
      noLink: true,
    });
    if (choice.response === 3 || choice.response < 0) {
      return { canceled: true };
    }
    const mode = choice.response === 0 ? 'h1' : choice.response === 1 ? 'standalone' : 'export';
    let versionDir = '';
    let destination = '';
    if (mode === 'export') {
      const save = await dialog.showSaveDialog(mainWindow!, {
        title: '导出 GeneratorLab 压缩包',
        defaultPath: (instance.id || 'generator') + '-generatorlab.zip',
        filters: [{ name: 'ZIP archive', extensions: ['zip'] }],
      });
      if (save.canceled || !save.filePath) {
        return { canceled: true };
      }
      destination = await validateExportPath(save.filePath);
    } else {
      const picked = await dialog.showOpenDialog(mainWindow!, {
        title: mode === 'h1'
          ? '选择已有的 Minecraft 26.3 + Fabric Loader 0.19.5 版本目录（将就地打 H1 补丁）'
          : '选择未打 H1 的 Minecraft 26.3 + Fabric Loader 0.19.5 版本目录（安装独立 runtime）',
        properties: ['openDirectory'],
      });
      if (picked.canceled || picked.filePaths.length === 0) {
        return { canceled: true };
      }
      versionDir = picked.filePaths[0];
      await validateFabric263VersionDirectory(versionDir);
    }
    const result = await bridge.compile(instance);
    try {
      const artifacts = await resolveInstallArtifacts();
      const manifest = result.manifest;
      if (mode === 'h1') {
        const installed = await installH1Version({
          versionDir, outDir: result.outDir, manifest,
          h1ModJar: artifacts.h1ModJar, patcherJar: artifacts.patcherJar,
        });
        const readmeOpenError = await openReadmeAfterInstall(installed.readmePath);
        return { canceled: false, mode: 'h1', versionDir: installed.versionDir, id: manifest.id,
          documentHash: manifest.documentHash, bundleHash: manifest.bundleHash,
          patchedNow: installed.patchedNow, alreadyPatched: installed.alreadyPatched,
          patchedClasses: installed.patchedClasses,
          backupJar: installed.backupJar, modJar: installed.modJar,
          packageDir: installed.packageDir, readmePath: installed.readmePath,
          disabledMods: installed.disabledMods, readmeOpenError };
      }
      if (mode === 'standalone') {
        const installed = await installStandaloneVersion({
          versionDir, outDir: result.outDir, manifest, runtimeJar: artifacts.runtimeJar,
        });
        const readmeOpenError = await openReadmeAfterInstall(installed.readmePath);
        return { canceled: false, mode: 'standalone', versionDir: installed.versionDir, id: manifest.id,
          documentHash: manifest.documentHash, bundleHash: manifest.bundleHash,
          modJar: installed.modJar, packageDir: installed.packageDir, readmePath: installed.readmePath,
          readmeOpenError };
      }
      const exported = await exportGeneratorZip({
        outDir: result.outDir, manifest, destination, artifacts,
      });
      return { canceled: false, mode: 'export', filePath: exported.filePath, id: manifest.id,
        documentHash: manifest.documentHash, bundleHash: manifest.bundleHash, entries: exported.entries };
    } finally {
      await fs.rm(path.dirname(result.outDir), { recursive: true, force: true });
    }
  });

  const managerSession = new VersionManagerSession<Electron.WebContents>();
  function managerRoot(event: Electron.IpcMainInvokeEvent, token: string): string {
    if (event.sender !== mainWindow?.webContents) throw new Error('Invalid version manager window');
    return managerSession.directory(event.sender, token);
  }

  ipcMain.handle('glab:manager-open', async (event) => {
    const picked = await dialog.showOpenDialog(mainWindow!, {
      title: '选择要管理的 Minecraft 26.3 + Fabric Loader 0.19.5 版本目录',
      properties: ['openDirectory'],
    });
    if (picked.canceled || picked.filePaths.length === 0) {
      return { canceled: true };
    }
    const versionDir = picked.filePaths[0];
    await validateFabric263VersionDirectory(versionDir);
    const entries = await listVersionGenerators(versionDir);
    const h1 = await checkedPath(path.join(versionDir, 'GENERATORLAB-H1-INSTALL.json'), 'file', true);
    const mode = h1 ? 'h1' : (await findFarlandsMods(versionDir)).length ? 'blocked' : 'standalone';
    const token = managerSession.select(event.sender, versionDir);
    return { canceled: false, versionDir, token, mode, entries };
  });

  ipcMain.handle('glab:manager-delete', async (event, token: string, id: string, bundleHash: string) =>
    deleteVersionGenerator(managerRoot(event, token), id, bundleHash));

  ipcMain.handle('glab:manager-add', async (event, project: Instance, token: string) => {
    const versionDir = managerRoot(event, token);
    await validateFabric263VersionDirectory(versionDir);
    const result = await bridge.compile(project);
    try {
      managerRoot(event, token);
      const artifacts = await resolveInstallArtifacts();
      managerRoot(event, token);
      const manifest = result.manifest;
      const h1 = await checkedPath(path.join(versionDir, 'GENERATORLAB-H1-INSTALL.json'), 'file', true);
      if (!h1 && (await findFarlandsMods(versionDir)).length) {
        throw new Error('This FarLands profile has no GeneratorLab H1 install marker. Use the installer to set up a dedicated profile.');
      }
      if (h1) {
        const installed = await installH1Version({
          versionDir, outDir: result.outDir, manifest,
          h1ModJar: artifacts.h1ModJar, patcherJar: artifacts.patcherJar,
        });
        return { mode: 'h1', id: manifest.id, patchedNow: installed.patchedNow,
          alreadyPatched: installed.alreadyPatched, disabledMods: installed.disabledMods,
          entries: await listVersionGenerators(versionDir) };
      }
      const installed = await installStandaloneVersion({
        versionDir, outDir: result.outDir, manifest, runtimeJar: artifacts.runtimeJar,
      });
      return { mode: 'standalone', id: manifest.id,
        entries: await listVersionGenerators(versionDir), modJar: installed.modJar };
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
  const capture = async (file: string, directory = outDir): Promise<void> => {
    await sleep(350);
    const image = await window.webContents.capturePage();
    await fs.writeFile(path.join(directory, file), image.toPNG());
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
    const worldDir = path.join(rootDir, 'build', 'generatorlab', 'v3');
    await fs.mkdir(worldDir, { recursive: true });
    await js('document.querySelector(\'.tab[data-tab="world"]\').click()');
    const world = await js(`(() => {
      const panel = document.getElementById('world-panel');
      const preview = () => JSON.parse(document.getElementById('world-preview').textContent);
      const initial = preview();
      const field = document.querySelector('#world-form [name="dimensionId"]');
      field.value = 'generatorlab:smoke_dimension';
      field.dispatchEvent(new Event('input', { bubbles: true }));
      return { visible: !panel.classList.contains('hidden'), initial, updated: preview() };
    })()`);
    if (!world.visible || world.initial.schema !== 'generatorlab.world/1'
      || world.initial.dimensionId !== 'generatorlab:my_dimension'
      || world.updated.dimensionId !== 'generatorlab:smoke_dimension') throw new Error('World tab smoke failed');
    await fs.writeFile(path.join(worldDir, 'editor-world-smoke.json'), JSON.stringify(world, null, 2) + '\n');
    await capture('editor-world-smoke.png', worldDir);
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
      + ' zoom:document.getElementById("graph-zoom-label")?.textContent,'
      + ' transform:document.getElementById("graph-world")?.style.transform,'
      + ' viewport:document.getElementById("graph-viewport")?.clientWidth,'
      + ' meta:document.getElementById("author-preview-meta")?.textContent,'
      + ' inspector:document.getElementById("graph-inspector")?.textContent})');
    const graphZoomTest = await js(
      '(()=>{const before=document.getElementById("graph-zoom-label")?.textContent;'
      + ' document.getElementById("graph-zoom-in").click(); const after=document.getElementById("graph-zoom-label")?.textContent;'
      + ' document.getElementById("graph-fit").click(); return {before, after};})()');
    graphInfo.zoomControl = graphZoomTest;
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
      + ' gutterLines:document.getElementById("java-gutter")?.textContent.split("\\n").length,'
      + ' highlightSpans:document.querySelectorAll("#java-highlight span").length,'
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
    process.exitCode = 1;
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
