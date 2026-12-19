import { app, BrowserWindow, dialog, ipcMain } from 'electron';
import { promises as fs } from 'node:fs';
import path from 'node:path';
import { CoreBridge, type Instance, type PreviewView } from './core';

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

  ipcMain.handle('glab:install-world', async (_event, instance: Instance) => {
    const picked = await dialog.showOpenDialog(mainWindow!, {
      title: '选择 Minecraft 世界目录（包含 level.dat）',
      properties: ['openDirectory'],
    });
    if (picked.canceled || picked.filePaths.length === 0) {
      return { canceled: true };
    }
    const worldDir = picked.filePaths[0];
    await fs.access(path.join(worldDir, 'level.dat'));
    const result = await bridge.compile(instance);
    try {
      const manifest = result.manifest;
      if (!/^[a-z][a-z0-9_]{1,31}$/.test(manifest.id)) {
        throw new Error('生成器 id 非法：' + manifest.id);
      }
      const root = path.join(worldDir, 'generatorlab');
      const boundFile = path.join(root, 'bound.json');
      try {
        const bound = JSON.parse(await fs.readFile(boundFile, 'utf8'));
        if (bound.id !== manifest.id || bound.documentHash !== manifest.documentHash
            || bound.bundleHash !== manifest.bundleHash) {
          throw new Error('该世界已绑定到另一个生成器构建（id=' + bound.id + '）；请用新世界');
        }
      } catch (error) {
        const code = (error as NodeJS.ErrnoException).code;
        if (code !== 'ENOENT') {
          throw error;
        }
      }
      const target = path.join(root, manifest.id);
      await fs.rm(target, { recursive: true, force: true });
      await fs.mkdir(path.dirname(target), { recursive: true });
      await fs.cp(result.outDir, target, { recursive: true });
      const configFile = path.join(worldDir, 'farlands.properties');
      let text = '';
      try {
        text = await fs.readFile(configFile, 'latin1');
      } catch (error) {
        if ((error as NodeJS.ErrnoException).code !== 'ENOENT') {
          throw error;
        }
      }
      text = upsertProperty(text, 'noise', 'generatorlab');
      text = upsertProperty(text, 'generatorlab.generator', manifest.id);
      if (!text.endsWith('\n')) {
        text += '\n';
      }
      await fs.writeFile(configFile, text, 'latin1');
      return {
        canceled: false,
        worldDir,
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
  const outDir = path.join(rootDir, 'build', 'generatorlab', 'm3');
  await fs.mkdir(outDir, { recursive: true });
  const deadline = Date.now() + 60000;
  let status = '';
  try {
    while (Date.now() < deadline) {
      status = await window.webContents.executeJavaScript(
        'document.getElementById("status")?.textContent || ""');
      if (status.includes('预览就绪')) {
        break;
      }
      await new Promise((resolve) => setTimeout(resolve, 500));
    }
    await new Promise((resolve) => setTimeout(resolve, 500));
    const image = await window.webContents.capturePage();
    await fs.writeFile(path.join(outDir, 'editor-smoke.png'), image.toPNG());
    const info = await window.webContents.executeJavaScript(
      '({title:document.title, status:document.getElementById("status")?.textContent,'
      + ' tab:document.querySelector(".tab.active")?.textContent,'
      + ' sidebar:[...document.querySelectorAll("#side-list button")].map(b=>b.textContent),'
      + ' params:[...document.querySelectorAll(".param")].length})');
    await fs.writeFile(path.join(outDir, 'editor-smoke.json'),
      JSON.stringify(info, null, 2) + '\n', 'utf8');
    console.log('SMOKE', JSON.stringify(info));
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
