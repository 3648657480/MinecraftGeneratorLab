import { spawn } from 'node:child_process';
import { promises as fs } from 'node:fs';
import os from 'node:os';
import path from 'node:path';

export interface TemplateParameter {
  key: string;
  label: string;
  type: string;
  defaultValue: number;
  min: number;
  max: number;
  description: string;
  unit: string;
}

export interface TemplateInfo {
  id: string;
  version: number;
  name: string;
  category: string;
  description: string;
  parameters: TemplateParameter[];
  precisions?: string[];
}

export interface Instance {
  schema: string;
  template: string;
  templateVersion: number;
  id: string;
  name: string;
  description?: string;
  parameters: Record<string, number>;
  precision?: 'portable' | 'exact';
}

export interface PresetInfo {
  filePath: string;
  fileName: string;
  instance: Instance;
}

export interface PreviewView {
  seed: string;
  xOrigin: string;
  zOrigin: string;
  verticalBottomY: string;
  sliceY: string;
  width: number;
  height: number;
}

export interface PreviewData {
  schema: string;
  id: string;
  documentHash: string;
  orientation: string;
  seed: number;
  origin: [string, string, string];
  width: number;
  height: number;
  step: number;
  min: number;
  max: number;
  nonFinite: number;
  values: Array<number | null>;
}

export interface CompileResult {
  outDir: string;
  manifest: {
    schema: string;
    id: string;
    entryClass: string;
    documentHash: string;
    bundleHash: string;
    classHashes: Record<string, string>;
    [key: string]: unknown;
  };
}

function instanceText(instance: unknown): string {
  return JSON.stringify(instance, null, 2) + '\n';
}

export class CoreBridge {
  constructor(private readonly rootDir: string) {}

  private libDir(): string {
    return path.join(this.rootDir, 'generatorlab-core', 'build', 'install', 'generatorlab-core', 'lib');
  }

  private async classpath(): Promise<string> {
    const files = await fs.readdir(this.libDir());
    const jars = files.filter((name) => name.endsWith('.jar')).sort();
    if (jars.length === 0) {
      throw new Error('generatorlab-core is not built: missing jars in ' + this.libDir());
    }
    return jars.map((name) => path.join(this.libDir(), name)).join(path.delimiter);
  }

  async run(args: string[], timeoutMs = 120000, outputLimit = Infinity): Promise<{ stdout: string; stderr: string }> {
    const cp = await this.classpath();
    const java = process.env.GENERATORLAB_JAVA || 'java';
    return await new Promise((resolve, reject) => {
      const child = spawn(
        java,
        ['-cp', cp, 'com.generatorlab.core.cli.Main', ...args],
        { cwd: this.rootDir, windowsHide: true, env: { ...process.env } },
      );
      let stdout = '';
      let stderr = '';
      let failure: Error | undefined;
      const stop = (message: string) => {
        if (failure) return;
        failure = new Error(message);
        child.kill('SIGKILL');
        child.stdout.destroy();
        child.stderr.destroy();
      };
      const checkOutput = (chunk: string) => {
        if (failure) return false;
        if (stdout.length + stderr.length + chunk.length <= outputLimit) return true;
        stop('generatorlab-core exceeded the command output limit');
        return false;
      };
      child.stdout.setEncoding('utf8');
      child.stderr.setEncoding('utf8');
      child.stdout.on('data', (chunk: string) => {
        if (checkOutput(chunk)) stdout += chunk;
      });
      child.stderr.on('data', (chunk: string) => {
        if (checkOutput(chunk)) stderr += chunk;
      });
      const timer = setTimeout(() => {
        stop('generatorlab-core timed out after ' + timeoutMs + ' ms');
      }, timeoutMs);
      child.on('error', (error) => {
        clearTimeout(timer);
        reject(new Error('cannot start Java core: ' + error.message));
      });
      child.on('close', (code) => {
        clearTimeout(timer);
        if (failure) {
          reject(failure);
        } else if (code === 0) {
          resolve({ stdout, stderr });
        } else {
          const detail = (stderr || stdout).trim();
          reject(new Error(detail || 'generatorlab-core exited with code ' + code));
        }
      });
    });
  }

  async templates(): Promise<TemplateInfo[]> {
    const { stdout } = await this.run(['templates']);
    return JSON.parse(stdout) as TemplateInfo[];
  }

  async presets(): Promise<PresetInfo[]> {
    const dir = path.join(this.rootDir, 'editor', 'presets');
    let names: string[];
    try {
      names = (await fs.readdir(dir)).filter((name) => name.endsWith('.glab.json')).sort();
    } catch {
      return [];
    }
    const result: PresetInfo[] = [];
    for (const fileName of names) {
      const filePath = path.join(dir, fileName);
      try {
        const instance = JSON.parse(await fs.readFile(filePath, 'utf8')) as Instance;
        result.push({ filePath, fileName, instance });
      } catch (error) {
        console.warn('skip bad preset', filePath, error);
      }
    }
    return result;
  }

  /** Materializes and compiles an instance into a bundle in a fresh temp directory. */
  async compile(instance: unknown): Promise<CompileResult> {
    const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-bundle-'));
    const instanceFile = path.join(dir, 'instance.glab.json');
    const outDir = path.join(dir, 'bundle');
    try {
      await fs.writeFile(instanceFile, instanceText(instance), 'utf8');
      await this.run(['compile', instanceFile, '--out', outDir]);
      const manifest = JSON.parse(await fs.readFile(path.join(outDir, 'manifest.json'), 'utf8'));
      return { outDir, manifest };
    } catch (error) {
      await fs.rm(dir, { recursive: true, force: true });
      throw error;
    }
  }

  /** Samples both preview slices with the same compiled generator. */
  async preview(instance: unknown, view: PreviewView): Promise<{ xy: PreviewData; xz: PreviewData }> {
    const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-preview-'));
    try {
      const instanceFile = path.join(dir, 'instance.glab.json');
      await fs.writeFile(instanceFile, instanceText(instance), 'utf8');
      const xyFile = path.join(dir, 'xy.json');
      const xzFile = path.join(dir, 'xz.json');
      const common = [
        '--width', String(view.width), '--height', String(view.height), '--step', '1',
        '--seed', String(view.seed),
      ];
      await this.run([
        'preview', instanceFile, '--orientation', 'xy',
        '--x', String(view.xOrigin), '--y', String(view.verticalBottomY), '--z', String(view.zOrigin),
        ...common, '--out', xyFile,
      ]);
      await this.run([
        'preview', instanceFile, '--orientation', 'xz',
        '--x', String(view.xOrigin), '--y', String(view.sliceY), '--z', String(view.zOrigin),
        ...common, '--out', xzFile,
      ]);
      const xy = JSON.parse(await fs.readFile(xyFile, 'utf8')) as PreviewData;
      const xz = JSON.parse(await fs.readFile(xzFile, 'utf8')) as PreviewData;
      return { xy, xz };
    } finally {
      await fs.rm(dir, { recursive: true, force: true });
    }
  }

  /** Materializes any project (instance, graph or document) into a Java generator document. */
  async materialize(input: unknown): Promise<any> {
    const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-materialize-'));
    try {
      const inputFile = path.join(dir, 'project.glab.json');
      const outputFile = path.join(dir, 'document.generator.json');
      await fs.writeFile(inputFile, instanceText(input), 'utf8');
      await this.run(['materialize', inputFile, '--out', outputFile]);
      return JSON.parse(await fs.readFile(outputFile, 'utf8'));
    } finally {
      await fs.rm(dir, { recursive: true, force: true });
    }
  }

  /** Builds a self-contained standalone Fabric mod jar from the prebuilt runtime. */
  async exportMod(input: unknown, runtimeJar: string, outJar: string): Promise<string> {
    const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-export-'));
    try {
      const inputFile = path.join(dir, 'project.glab.json');
      await fs.writeFile(inputFile, instanceText(input), 'utf8');
      const { stdout } = await this.run(['export', inputFile, '--runtime', runtimeJar, '--out', outJar], 240000);
      return stdout.trim();
    } finally {
      await fs.rm(dir, { recursive: true, force: true });
    }
  }
}
