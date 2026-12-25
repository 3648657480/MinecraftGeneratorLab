type Tab = 'tune' | 'template' | 'author' | 'world' | 'terrain';
type WorldProfile = import('../world').WorldProfile;

interface TemplateParameter {
  key: string;
  label: string;
  type: string;
  defaultValue: number;
  min: number;
  max: number;
  description: string;
  unit: string;
}

interface TemplateInfo {
  id: string;
  version: number;
  name: string;
  category: string;
  description: string;
  parameters: TemplateParameter[];
  precisions?: string[];
}

interface Instance {
  schema: string;
  template: string;
  templateVersion: number;
  id: string;
  name: string;
  description?: string;
  parameters: Record<string, number>;
  precision?: 'portable' | 'exact';
}

interface PresetInfo {
  filePath: string;
  fileName: string;
  instance: Instance;
}

interface VersionGeneratorEntry {
  id: string;
  bundleHash: string;
  name: string;
}

interface PreviewView {
  seed: string;
  xOrigin: string;
  zOrigin: string;
  verticalBottomY: string;
  sliceY: string;
  width: number;
  height: number;
}

interface PreviewData {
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

interface GlabApi {
  defaultWorldProfile(): WorldProfile;
  terrainStarter(): import('../terrain').TerrainDraft;
  terrainTemplates(): import('../terrain').TerrainDraft[];
  terrainParameterizedFlat(block: string, y: string): import('../terrain').TerrainDraft;
  terrainPreview(draft: import('../terrain').TerrainDraft, view: import('../terrain-preview').TerrainView):
    Promise<import('../terrain-preview').TerrainPreview>;
  terrainBuild(draft: import('../terrain').TerrainDraft, switches?: string[]):
    Promise<import('../terrain-worker').TerrainBuild | null>;
  terrainExportZip(packDir: string): Promise<(import('../terrain-worker').TerrainZipExport & { filePath: string }) | null>;
  terrainImportZip(): Promise<import('../terrain-worker').TerrainBuild | null>;
  terrainLoadPackDocument(packDir: string): Promise<import('../terrain').TerrainDraft>;
  terrainLibraryList(): Promise<{ versionDir: string; packs: Array<{ id: string; name: string; hash: string; packDir: string }> } | null>;
  terrainLibraryOpen(packDir: string): Promise<import('../terrain').TerrainDraft>;
  terrainSaveDocument(draft: import('../terrain').TerrainDraft): Promise<string | null>;
  terrainOpenDocument(): Promise<{ draft: import('../terrain').TerrainDraft; filePath: string } | null>;
  worldExport(profile: WorldProfile): Promise<{ canceled: boolean; filePath?: string }>;
  worldInstall(profile: WorldProfile): Promise<{ canceled: boolean; packDir?: string; readmePath?: string }>;
  info(): Promise<{ name: string; version: string; rootDir: string }>;
  templates(): Promise<TemplateInfo[]>;
  presets(): Promise<PresetInfo[]>;
  preview(instance: unknown, view: PreviewView): Promise<{ xy: PreviewData; xz: PreviewData }>;
  saveInstance(instance: Instance, filePath: string | null): Promise<{ canceled: boolean; filePath?: string }>;
  saveInstances(instances: Instance[]): Promise<{ canceled: boolean; filePaths?: string[] }>;
  openInstance(): Promise<{ canceled: boolean; filePath?: string; instance?: Instance }>;
  compile(instance: unknown): Promise<{ manifest: { id: string; documentHash: string; bundleHash: string; classHashes: Record<string, string> } }>;
  installGenerator(instance: unknown): Promise<{
    canceled: boolean; mode?: 'h1' | 'standalone' | 'export'; versionDir?: string; packageDir?: string;
    id?: string; documentHash?: string; bundleHash?: string; filePath?: string; readmePath?: string;
    patchedNow?: boolean; alreadyPatched?: boolean; modJar?: string; backupJar?: string; entries?: string[];
    disabledMods?: string[]; readmeOpenError?: string;
  }>;
  managerOpen(): Promise<{ canceled: boolean; versionDir?: string; token?: string; mode?: ManagerMode; entries?: VersionGeneratorEntry[] }>;
  managerAdd(project: unknown, token: string): Promise<{
    mode?: 'h1' | 'standalone'; id?: string; patchedNow?: boolean; alreadyPatched?: boolean;
    disabledMods?: string[]; entries?: VersionGeneratorEntry[]; modJar?: string;
  }>;
  managerDelete(token: string, id: string, bundleHash: string): Promise<{
    versionDir: string; id: string; bundleHash: string; removed: string; entries: VersionGeneratorEntry[];
  }>;
  materialize(input: unknown): Promise<JavaDocument>;
  example(which: string): Promise<GraphProject | JavaDocument>;
  exportMod(project: unknown): Promise<{ canceled: boolean; filePath?: string; stdout?: string }>;
}

interface GraphNode {
  id: string;
  type: string;
  inputs?: Record<string, string>;
  params?: Record<string, number>;
  x?: number;
  y?: number;
}

interface GraphProject {
  schema: 'generatorlab.graph/1';
  id: string;
  name: string;
  description?: string;
  precision?: 'portable' | 'exact';
  nodes: GraphNode[];
}

interface JavaDocument {
  schema: 'generatorlab.document/1';
  apiVersion: number;
  capability: string;
  kind: string;
  id: string;
  name: string;
  description?: string;
  source: { entryClass: string; files: Record<string, string> };
}

interface Window {
  glab: GlabApi;
}

const byId = <T extends Element>(id: string): T => document.getElementById(id) as unknown as T;

let templates: TemplateInfo[] = [];
let presets: PresetInfo[] = [];
type ManagerMode = 'h1' | 'standalone' | 'blocked';
let managerState: { token: string; busy: boolean; mode: ManagerMode; versionDir: string; entries: VersionGeneratorEntry[] } | null = null;
let activeTab: Tab = 'tune';
let current: Instance | null = null;
let currentFile: string | null = null;
let currentTemplate: TemplateInfo | null = null;
let selectedPresetId: string | null = null;
let previewTimer: number | undefined;
let previewSeq = 0;
let lastPreview: { xy: PreviewData; xz: PreviewData; view: PreviewView } | null = null;

type AuthorMode = 'graph' | 'java';
let authorMode: AuthorMode = 'graph';
let authorGraph: GraphProject | null = null;
let authorJava: JavaDocument | null = null;
let authorFilePath: string | null = null;
let selectedNodeId: string | null = null;
let javaWarningAcknowledged = false;
let pendingJavaAction: (() => void) | null = null;
let authorPreviewTimer: number | undefined;
let authorPreviewSeq = 0;
let authorLastPreview: { xy: PreviewData; xz: PreviewData; view: PreviewView } | null = null;
const graphView = { x: 20, y: 20, zoom: 1 };
let graphViewNeedsFit = true;

const initialView: PreviewView = {
  seed: '1729',
  xOrigin: '-80',
  zOrigin: '-60',
  verticalBottomY: '-16',
  sliceY: '64',
  width: 160,
  height: 120,
};
const view: PreviewView = { ...initialView };

function clone<T>(value: T): T {
  return JSON.parse(JSON.stringify(value)) as T;
}

function bigAdd(base: string, offset: number): string {
  return (BigInt(base) + BigInt(offset)).toString();
}

function shortError(error: unknown): string {
  const message = error instanceof Error ? error.message : String(error);
  return message
    .replace(/^Error invoking remote method '[^']+':\s*(Error:\s*)?/, '')
    .split('\n')[0]
    .slice(0, 240);
}

function setStatus(text: string, kind: '' | 'ok' | 'err' | 'busy' = ''): void {
  const element = byId<HTMLDivElement>('status');
  element.textContent = text;
  element.className = 'status' + (kind ? ' ' + kind : '');
  element.title = text;
}

function findTemplate(instance: Instance): TemplateInfo | null {
  return templates.find((t) => t.id === instance.template && t.version === instance.templateVersion) ?? null;
}

async function init(): Promise<void> {
  wireStaticEvents();
  wireAuthorEvents();
  wireTerrainV2Events();
  setupHover('xy');
  setupHover('xz');
  setupAuthorHover('xy');
  setupAuthorHover('xz');
  try {
    const loaded = await Promise.all([window.glab.templates(), window.glab.presets()]);
    templates = loaded[0];
    presets = loaded[1];
  } catch (error) {
    setStatus('初始化失败：' + shortError(error), 'err');
    return;
  }
  setActiveTab('tune', true);
  if (presets.length > 0) {
    openInstance(clone(presets[0].instance), null);
    selectedPresetId = presets[0].instance.id;
    renderSidebar();
  } else {
    renderSidebar();
    showEmpty();
  }
}

function wireStaticEvents(): void {
  document.querySelectorAll<HTMLButtonElement>('.tab').forEach((tab) => {
    tab.addEventListener('click', () => {
      setActiveTab(tab.dataset.tab as Tab, false);
    });
  });
  byId<HTMLButtonElement>('btn-save').addEventListener('click', () => void saveCurrent());
  byId<HTMLButtonElement>('btn-compile').addEventListener('click', () => void compileCurrent());
  byId<HTMLButtonElement>('btn-promote').addEventListener('click', () => void promoteCurrent());
  byId<HTMLButtonElement>('btn-export').addEventListener('click', () => void exportProject());
  byId<HTMLButtonElement>('btn-install').addEventListener('click', () => void installCurrent());
  byId<HTMLInputElement>('inst-name').addEventListener('input', () => {
    if (!current) {
      return;
    }
    current.name = byId<HTMLInputElement>('inst-name').value;
    schedulePreview();
  });
  byId<HTMLInputElement>('inst-id').addEventListener('input', () => {
    if (!current) {
      return;
    }
    const input = byId<HTMLInputElement>('inst-id');
    const ok = /^[a-z][a-z0-9_]{1,31}$/.test(input.value);
    input.classList.toggle('invalid', !ok);
    if (ok) {
      current.id = input.value;
      schedulePreview();
    } else {
      setStatus('ID 必须匹配 [a-z][a-z0-9_]{1,31}', 'err');
    }
  });
  byId<HTMLButtonElement>('manager-close').addEventListener('click', () => {
    byId('generator-manager').classList.add('hidden');
    managerState = null;
  });
  byId<HTMLButtonElement>('manager-add').addEventListener('click', () => void managerAddCurrent());
}

function setActiveTab(tab: Tab, initial: boolean): void {
  activeTab = tab;
  document.querySelectorAll<HTMLButtonElement>('.tab').forEach((button) => {
    button.classList.toggle('active', button.dataset.tab === tab);
  });
  renderSidebar();
  const tv2 = tab === 'world' || tab === 'terrain';
  byId('terrain-v2-panel').classList.toggle('hidden', tab !== 'terrain');
  byId('world-v2-panel').classList.toggle('hidden', tab !== 'world');
  document.querySelector('.sidebar')?.classList.toggle('hidden', tv2);
  if (tv2) {
    byId('editor').classList.add('hidden');
    byId('empty').classList.add('hidden');
    byId('author-panel').classList.add('hidden');
    renderTerrainV2Pages();
    setStatus(tab === 'world' ? '世界布局计划图' : '地形高度预览');
    return;
  }
  if (tab === 'author') {
    byId('editor').classList.add('hidden');
    byId('empty').classList.add('hidden');
    byId('author-panel').classList.remove('hidden');
    void ensureAuthorLoaded();
    renderAuthor();
    return;
  }
  byId('author-panel').classList.add('hidden');
  if (current && currentTemplate) {
    byId('empty').classList.add('hidden');
    byId('editor').classList.remove('hidden');
    if (!initial && document.querySelectorAll('.param').length === 0) {
      renderEditor();
    }
  } else {
    showEmpty();
  }
}

function wireWorldEvents(): void {
  const form = byId<HTMLFormElement>('world-form');
  const biomePreset = byId<HTMLSelectElement>('world-biome-preset');
  const field = (name: string) => form.elements.namedItem(name) as HTMLInputElement;
  const name = (key: string) => field(key).value;
  const number = (key: string) => field(key).valueAsNumber;
  const checked = (key: string) => field(key).checked;
  const profile = (): WorldProfile => ({
    schema: 'generatorlab.world/1',
    name: name('name'),
    dimensionId: name('dimensionId'),
    dimensionType: {
      minY: number('minY'), height: number('height'), logicalHeight: number('logicalHeight'),
      ambientLight: number('ambientLight'), hasSkylight: checked('hasSkylight'), hasCeiling: checked('hasCeiling'),
    },
    noiseSettings: {
      seaLevel: number('seaLevel'), defaultBlock: name('defaultBlock'), defaultFluid: name('defaultFluid'),
      disableMobGeneration: checked('disableMobGeneration'), biome: name('biome'),
    },
  });
  const refresh = () => {
    biomePreset.value = name('biome');
    if (biomePreset.selectedIndex === -1) biomePreset.value = '';
    byId('world-preview').textContent = JSON.stringify(profile(), null, 2);
  };
  const reset = () => {
    const defaults = window.glab.defaultWorldProfile();
    const { schema: _schema, dimensionType, noiseSettings, ...identity } = defaults;
    for (const [key, value] of Object.entries({ ...identity, ...dimensionType, ...noiseSettings })) {
      if (typeof value === 'boolean') field(key).checked = value;
      else field(key).value = String(value);
    }
    refresh();
  };
  const actions = [byId<HTMLButtonElement>('world-export'), byId<HTMLButtonElement>('world-install')];
  form.addEventListener('input', (event) => {
    if (event.target === biomePreset) {
      if (!biomePreset.value) {
        field('biome').focus();
        return;
      }
      field('biome').value = biomePreset.value;
    }
    refresh();
  });
  form.addEventListener('submit', (event) => event.preventDefault());
  byId('world-reset').addEventListener('click', reset);
  const run = async (install: boolean) => {
    if (!form.reportValidity()) {
      setStatus('请检查世界配置表单中的字段', 'err');
      return;
    }
    for (const action of actions) action.disabled = true;
    setStatus(install ? '正在安装世界数据包…' : '正在导出世界数据包…', 'busy');
    try {
      const data = profile();
      if (install) {
        const result = await window.glab.worldInstall(data);
        if (!result.canceled) {
          setStatus('已安装。重新打开世界后生效。说明文件：' + result.readmePath, 'ok');
          return;
        }
      } else {
        const result = await window.glab.worldExport(data);
        if (!result.canceled) {
          setStatus('ZIP 已导出：' + result.filePath, 'ok');
          return;
        }
      }
      setStatus('已取消');
    } catch (error) {
      setStatus(shortError(error), 'err');
    } finally {
      for (const action of actions) action.disabled = false;
    }
  };
  actions[0].addEventListener('click', () => void run(false));
  actions[1].addEventListener('click', () => void run(true));
  reset();
}

function showEmpty(): void {
  byId('editor').classList.add('hidden');
  byId('author-panel').classList.add('hidden');
  byId('empty').classList.remove('hidden');
}

function renderSidebar(): void {
  const title = byId<HTMLHeadingElement>('side-title');
  const hint = byId<HTMLParagraphElement>('side-hint');
  const list = byId<HTMLDivElement>('side-list');
  const actions = byId<HTMLDivElement>('side-actions');
  list.innerHTML = '';
  actions.innerHTML = '';
  if (activeTab === 'tune') {
    title.textContent = '预设 · 调参';
    hint.textContent = '打开已有预设或实例，只调整它暴露的参数。改动后另存为新实例，不覆盖预设。';
    for (const preset of presets) {
      const button = document.createElement('button');
      button.className = 'side-item' + (selectedPresetId === preset.instance.id ? ' selected' : '');
      const name = document.createElement('span');
      name.className = 'name';
      name.textContent = preset.instance.name;
      const desc = document.createElement('span');
      desc.className = 'desc';
      desc.textContent = preset.instance.template + '@' + preset.instance.templateVersion
        + '  ·  ' + preset.fileName;
      button.append(name, desc);
      button.addEventListener('click', () => {
        selectedPresetId = preset.instance.id;
        openInstance(clone(preset.instance), null);
        renderSidebar();
      });
      list.appendChild(button);
    }
    if (presets.length === 0) {
      const empty = document.createElement('p');
      empty.className = 'hint';
      empty.textContent = '（没有预设文件）';
      list.appendChild(empty);
    }
  } else if (activeTab === 'template') {
    title.textContent = '模板 · 新建';
    hint.textContent = '选一个官方模板，用 schema 默认值新建生成器实例；参数表单会自动生成。';
    for (const template of templates) {
      const card = document.createElement('div');
      card.className = 'side-item';
      const name = document.createElement('span');
      name.className = 'name';
      name.textContent = template.name;
      const desc = document.createElement('span');
      desc.className = 'desc';
      desc.textContent = template.id + '@' + template.version + ' · ' + template.category
        + ' — ' + template.description.slice(0, 80);
      const row = document.createElement('div');
      row.className = 'row';
      for (const [precision, label] of [['exact', 'Exact（H1 极限）'], ['portable', 'Portable（原版兼容）']] as const) {
        const pick = document.createElement('button');
        pick.className = 'btn';
        pick.textContent = label;
        pick.addEventListener('click', () => newFromTemplate(template, precision));
        row.appendChild(pick);
      }
      const pair = document.createElement('button');
      pair.className = 'btn';
      pair.textContent = '成对创建…';
      pair.addEventListener('click', () => void saveTemplatePair(template));
      row.appendChild(pair);
      card.append(name, desc, row);
      list.appendChild(card);
    }
  } else {
    title.textContent = '编写 · Author';
    hint.textContent = '模板与预设最终都是同一份生成器；要改结构时升层到这里。';
  }
  const openButton = document.createElement('button');
  openButton.className = 'btn';
  openButton.textContent = '打开实例…';
  openButton.addEventListener('click', () => void openInstanceDialog());
  actions.appendChild(openButton);
  const manageButton = document.createElement('button');
  manageButton.className = 'btn';
  manageButton.textContent = '管理版本生成器…';
  manageButton.addEventListener('click', () => void openManager());
  actions.appendChild(manageButton);
  if (activeTab === 'template') {
    const note = document.createElement('p');
    note.className = 'hint';
    note.textContent = '新实例的 id 会以 my_ 开头；可在表单顶部修改。';
    actions.appendChild(note);
  }
}

function makeInstanceFromTemplate(template: TemplateInfo, precision: 'portable' | 'exact',
    suffix = ''): Instance {
  let id = 'my_' + template.id.replace(/\./g, '_') + suffix;
  if (id.length > 32) {
    id = id.slice(0, 32);
  }
  const params: Record<string, number> = {};
  for (const spec of template.parameters) {
    params[spec.key] = spec.defaultValue;
  }
  return {
    schema: 'generatorlab.instance/1',
    template: template.id,
    templateVersion: template.version,
    id,
    name: template.name,
    description: template.description,
    parameters: params,
    precision,
  };
}

function newFromTemplate(template: TemplateInfo, precision: 'portable' | 'exact'): void {
  current = makeInstanceFromTemplate(template, precision);
  currentFile = null;
  currentTemplate = template;
  selectedPresetId = null;
  renderEditor();
  schedulePreview(20);
  setStatus('已从模板新建：' + template.name + ' · ' + precision, 'ok');
}

async function saveTemplatePair(template: TemplateInfo): Promise<void> {
  const exact = makeInstanceFromTemplate(template, 'exact', '_exact');
  const portable = makeInstanceFromTemplate(template, 'portable', '_portable');
  try {
    const result = await window.glab.saveInstances([exact, portable]);
    if (result.canceled) {
      setStatus('已取消成对创建');
      return;
    }
    setStatus('已成对保存两个独立实例：' + (result.filePaths ?? []).join(' · '), 'ok');
  } catch (error) {
    setStatus('成对创建失败：' + shortError(error), 'err');
  }
}

function openInstance(instance: Instance, filePath: string | null): void {
  const template = findTemplate(instance);
  if (!template) {
    setStatus('找不到实例引用的模板 ' + instance.template + '@' + instance.templateVersion, 'err');
    return;
  }
  current = clone(instance);
  currentFile = filePath;
  currentTemplate = template;
  renderEditor();
  schedulePreview(20);
}

async function openInstanceDialog(): Promise<void> {
  try {
    const result = await window.glab.openInstance();
    if (result.canceled || !result.instance) {
      return;
    }
    selectedPresetId = null;
    openInstance(result.instance, result.filePath ?? null);
    setStatus('已打开 ' + (result.filePath ?? ''), 'ok');
    renderSidebar();
  } catch (error) {
    setStatus('打开失败：' + shortError(error), 'err');
  }
}

function renderEditor(): void {
  if (!current || !currentTemplate) {
    showEmpty();
    return;
  }
  byId('empty').classList.add('hidden');
  byId('author-panel').classList.add('hidden');
  byId('editor').classList.remove('hidden');
  byId<HTMLInputElement>('inst-name').value = current.name;
  byId<HTMLInputElement>('inst-id').value = current.id;
  byId<HTMLInputElement>('inst-id').classList.remove('invalid');
  byId<HTMLSpanElement>('inst-template').textContent =
    current.template + '@' + current.templateVersion + ' · ' + currentTemplate.category
    + ' · ' + (current.precision ?? 'portable');
  renderParamForm();
  renderViewControls();
  byId('xy-readout').textContent = '把鼠标移到图上读取密度';
  byId('xz-readout').textContent = '把鼠标移到图上读取密度';
}

function renderParamForm(): void {
  const form = byId<HTMLDivElement>('param-form');
  form.innerHTML = '';
  if (!current || !currentTemplate) {
    return;
  }
  for (const spec of currentTemplate.parameters) {
    const row = document.createElement('div');
    row.className = 'param';
    const label = document.createElement('label');
    label.textContent = spec.label;
    const code = document.createElement('code');
    code.textContent = spec.key;
    label.appendChild(code);
    const input = document.createElement('input');
    input.type = 'number';
    input.step = spec.type === 'int' ? '1' : 'any';
    input.min = String(spec.min);
    input.max = String(spec.max);
    input.value = String(current.parameters[spec.key]);
    input.title = spec.description;
    input.addEventListener('input', () => {
      if (!current) {
        return;
      }
      const text = input.value.trim();
      const value = Number(text);
      const valid = text !== '' && Number.isFinite(value) && value >= spec.min && value <= spec.max
        && (spec.type !== 'int' || Number.isInteger(value));
      input.classList.toggle('invalid', !valid);
      if (!valid) {
        setStatus('参数 ' + spec.key + ' 无效：' + text + '（要求 ' + spec.min + ' … ' + spec.max
          + (spec.type === 'int' ? ' 整数' : '') + '）', 'err');
        return;
      }
      current.parameters[spec.key] = value;
      schedulePreview();
    });
    const desc = document.createElement('span');
    desc.className = 'pdesc';
    desc.textContent = spec.description + '  ';
    const range = document.createElement('span');
    range.className = 'range';
    range.textContent = '[' + spec.min + ' … ' + spec.max + (spec.unit ? ' ' + spec.unit : '') + ']';
    desc.appendChild(range);
    row.append(label, input, desc);
    form.appendChild(row);
  }
}

function renderViewControls(): void {
  const host = byId<HTMLDivElement>('view-controls');
  host.innerHTML = '';
  const seedLabel = document.createElement('label');
  seedLabel.textContent = '世界种子 (seed)';
  const seedInput = document.createElement('input');
  seedInput.type = 'text';
  seedInput.inputMode = 'numeric';
  seedInput.value = view.seed;
  seedInput.addEventListener('input', () => {
    const text = seedInput.value.trim();
    if (!/^[+-]?\d+$/.test(text)) {
      seedInput.classList.add('invalid');
      return;
    }
    seedInput.classList.remove('invalid');
    view.seed = text;
    schedulePreview();
  });
  seedLabel.appendChild(seedInput);
  host.appendChild(seedLabel);
  const fields: Array<['xOrigin' | 'zOrigin' | 'verticalBottomY' | 'sliceY', string]> = [
    ['xOrigin', 'X 原点 (BigInt 十进制)'],
    ['zOrigin', 'Z 原点 (BigInt 十进制)'],
    ['verticalBottomY', 'X–Y 剖面底部 Y'],
    ['sliceY', 'X–Z 切片高度 Y'],
  ];
  for (const [key, labelText] of fields) {
    const label = document.createElement('label');
    label.textContent = labelText;
    const input = document.createElement('input');
    input.type = 'text';
    input.inputMode = 'numeric';
    input.value = view[key];
    input.addEventListener('input', () => {
      const text = input.value.trim();
      if (!/^[+-]?\d+$/.test(text)) {
        input.classList.add('invalid');
        return;
      }
      input.classList.remove('invalid');
      view[key] = text;
      schedulePreview();
    });
    label.appendChild(input);
    host.appendChild(label);
  }
  const info = document.createElement('p');
  info.className = 'hint';
  info.style.gridColumn = '1 / -1';
  info.textContent = '预览尺寸固定 160×120，步长 1。修改种子或坐标后重新计算。';
  host.appendChild(info);
}

function schedulePreview(delay = 280): void {
  if (!current || activeTab === 'author') {
    return;
  }
  window.clearTimeout(previewTimer);
  previewTimer = window.setTimeout(() => void runPreview(), delay);
}

async function runPreview(): Promise<void> {
  if (!current) {
    return;
  }
  const seq = ++previewSeq;
  setStatus('正在计算预览…', 'busy');
  try {
    const viewAtRequest = { ...view };
    const result = await window.glab.preview(clone(current), viewAtRequest);
    if (seq !== previewSeq) {
      return;
    }
    lastPreview = { xy: result.xy, xz: result.xz, view: viewAtRequest };
    drawPreview('xy', result.xy);
    drawPreview('xz', result.xz);
    updateMeta('xy', result.xy);
    updateMeta('xz', result.xz);
    byId('xy-readout').textContent = '把鼠标移到图上读取密度';
    byId('xz-readout').textContent = '把鼠标移到图上读取密度';
    setStatus('预览就绪 · ' + result.xy.id + ' · ' + result.xy.documentHash.slice(0, 12) + '…', 'ok');
  } catch (error) {
    if (seq !== previewSeq) {
      return;
    }
    setStatus('预览失败：' + shortError(error), 'err');
  }
}

function colorFor(value: number, bound: number): [number, number, number] {
  if (!Number.isFinite(value)) {
    return [255, 0, 220];
  }
  const t = Math.min(1, Math.abs(value / bound));
  const k = Math.pow(t, 0.6);
  const base: [number, number, number] = [13, 19, 34];
  const target: [number, number, number] = value >= 0 ? [255, 146, 80] : [70, 150, 255];
  return [
    Math.round(base[0] + (target[0] - base[0]) * k),
    Math.round(base[1] + (target[1] - base[1]) * k),
    Math.round(base[2] + (target[2] - base[2]) * k),
  ];
}

function drawPreview(orientation: 'xy' | 'xz', data: PreviewData, prefix = ''): void {
  const canvas = byId<HTMLCanvasElement>(prefix + 'canvas-' + orientation);
  const context = canvas.getContext('2d');
  if (!context) {
    return;
  }
  const image = context.createImageData(data.width, data.height);
  const bound = Math.max(Math.abs(data.min), Math.abs(data.max), 1e-9);
  for (let row = 0; row < data.height; row++) {
    for (let column = 0; column < data.width; column++) {
      const value = data.values[row * data.width + column];
      const [r, g, b] = value === null ? [255, 0, 220] as [number, number, number]
        : colorFor(value, bound);
      const displayRow = orientation === 'xy' ? data.height - 1 - row : row;
      const index = (displayRow * data.width + column) * 4;
      image.data[index] = r;
      image.data[index + 1] = g;
      image.data[index + 2] = b;
      image.data[index + 3] = 255;
    }
  }
  context.putImageData(image, 0, 0);
  canvas.title = orientation === 'xy'
    ? 'X–Y 竖直剖面：越往上 Y 越大'
    : 'X–Z 水平切片：行 = Z（向下增大）';
}

function addScaled(origin: string, span: number, step: number): string {
  return (BigInt(origin) + BigInt(span) * BigInt(step)).toString();
}

function updateMeta(orientation: 'xy' | 'xz', data: PreviewData): void {
  const [ox, oy, oz] = data.origin;
  const maxX = addScaled(ox, data.width - 1, data.step);
  let text: string;
  if (orientation === 'xy') {
    text = 'x ' + ox + '…' + maxX + ' · y ' + oy + '…' + addScaled(oy, data.height - 1, data.step)
      + ' · z=' + oz;
  } else {
    text = 'x ' + ox + '…' + maxX + ' · z ' + oz + '…' + addScaled(oz, data.height - 1, data.step)
      + ' · y=' + oy;
  }
  byId(orientation + '-meta').textContent = text + ' · min=' + data.min.toFixed(2)
    + ' max=' + data.max.toFixed(2);
}

function setupHover(orientation: 'xy' | 'xz'): void {
  const canvas = byId<HTMLCanvasElement>('canvas-' + orientation);
  canvas.addEventListener('mousemove', (event) => {
    if (!lastPreview) {
      return;
    }
    const data = lastPreview[orientation];
    const rect = canvas.getBoundingClientRect();
    const column = Math.min(data.width - 1,
      Math.max(0, Math.floor((event.clientX - rect.left) / rect.width * data.width)));
    const displayRow = Math.min(data.height - 1,
      Math.max(0, Math.floor((event.clientY - rect.top) / rect.height * data.height)));
    const row = orientation === 'xy' ? data.height - 1 - displayRow : displayRow;
    const value = data.values[row * data.width + column];
    const currentView = lastPreview.view;
    let x: string;
    let y: string;
    let z: string;
    if (orientation === 'xy') {
      x = bigAdd(currentView.xOrigin, column * data.step);
      y = bigAdd(currentView.verticalBottomY, row * data.step);
      z = currentView.zOrigin;
    } else {
      x = bigAdd(currentView.xOrigin, column * data.step);
      y = currentView.sliceY;
      z = bigAdd(currentView.zOrigin, row * data.step);
    }
    byId(orientation + '-readout').textContent = '密度=' + (value === null ? 'NaN' : value.toFixed(4))
      + '  @ (' + x + ', ' + y + ', ' + z + ')';
  });
  canvas.addEventListener('mouseleave', () => {
    byId(orientation + '-readout').textContent = '把鼠标移到图上读取密度';
  });
}

async function saveCurrent(): Promise<void> {
  if (!current) {
    return;
  }
  try {
    const result = await window.glab.saveInstance(clone(current), currentFile);
    if (result.canceled) {
      return;
    }
    currentFile = result.filePath ?? null;
    setStatus('已保存：' + (result.filePath ?? ''), 'ok');
  } catch (error) {
    setStatus('保存失败：' + shortError(error), 'err');
  }
}

async function compileCurrent(): Promise<void> {
  if (!current) {
    return;
  }
  setStatus('正在编译生成器包…', 'busy');
  try {
    const result = await window.glab.compile(clone(current));
    setStatus('编译成功 · hash ' + result.manifest.documentHash.slice(0, 16) + '… · '
      + Object.keys(result.manifest.classHashes).length + ' class', 'ok');
  } catch (error) {
    setStatus('编译失败：' + shortError(error), 'err');
  }
}

async function installProject(project: unknown): Promise<void> {
  setStatus('正在准备安装/导出…', 'busy');
  try {
    const result = await window.glab.installGenerator(project);
    if (result.canceled) {
      setStatus('已取消安装/导出');
      return;
    }
    if (result.mode === 'h1') {
      setStatus('已在 H1 版本打好补丁并安装：' + (result.versionDir ?? '') + ' · ' + (result.id ?? '')
        + ' · ' + (result.patchedNow ? 'jar 已打补丁' : '已有 H1 补丁（未重打）')
        + (result.disabledMods?.length ? ' · 已自动禁用 Fabric API ' + result.disabledMods.length + ' 个' : '')
        + (result.readmeOpenError ? ' · README 打开失败：' + result.readmeOpenError : ' · 已打开 README'), 'ok');
    } else if (result.mode === 'standalone') {
      setStatus('已安装独立 Fabric 版本：' + (result.versionDir ?? '') + ' · ' + (result.id ?? '')
        + (result.readmeOpenError ? ' · README 打开失败：' + result.readmeOpenError : ' · 已打开 README'), 'ok');
    } else {
      setStatus('已导出 ZIP：' + (result.filePath ?? ''), 'ok');
    }
  } catch (error) {
    setStatus('安装/导出失败：' + shortError(error), 'err');
  }
}

async function installCurrent(): Promise<void> {
  if (!current) {
    return;
  }
  await installProject(clone(current));
}

function renderManager(): void {
  if (!managerState) {
    return;
  }
  byId('manager-version').textContent = '版本目录：' + managerState.versionDir;
  const builtins = byId<HTMLDivElement>('manager-builtins');
  builtins.textContent = managerState.mode === 'h1'
    ? 'H1：pre118 · post118 · mc263 · mc263_debug · cwg（内置，不可删除）'
    : managerState.mode === 'standalone' ? '独立 Fabric' : '已有 FarLands 模组，缺少 Lab H1 安装记录';
  byId<HTMLButtonElement>('manager-add').disabled = managerState.mode === 'blocked';
  const list = byId<HTMLDivElement>('manager-list');
  list.innerHTML = '';
  if (managerState.entries.length === 0) {
    const empty = document.createElement('div');
    empty.className = 'manager-empty';
    empty.textContent = '还没有自定义生成器。可点“添加当前生成器到此版本”。';
    list.appendChild(empty);
    return;
  }
  for (const entry of managerState.entries) {
    const row = document.createElement('div');
    row.className = 'manager-row';
    const info = document.createElement('div');
    info.className = 'manager-info';
    const name = document.createElement('div');
    name.className = 'manager-name';
    name.textContent = entry.name + '  (' + entry.id + ')';
    const meta = document.createElement('div');
    meta.className = 'manager-meta';
    meta.textContent = (managerState.mode === 'h1' ? 'lab:' : 'generator=') + entry.id + '@' + entry.bundleHash;
    info.append(name, meta);
    const remove = document.createElement('button');
    remove.className = 'btn';
    remove.textContent = '删除';
    remove.addEventListener('click', () => void managerDeleteEntry(entry));
    row.append(info, remove);
    list.appendChild(row);
  }
}

async function openManager(): Promise<void> {
  try {
    const result = await window.glab.managerOpen();
    if (result.canceled || !result.versionDir || !result.token || !result.mode) {
      return;
    }
    managerState = { token: result.token, mode: result.mode, busy: false, versionDir: result.versionDir, entries: result.entries ?? [] };
    byId('manager-status').textContent = '';
    renderManager();
    byId('generator-manager').classList.remove('hidden');
  } catch (error) {
    setStatus('打开管理器失败：' + shortError(error), 'err');
  }
}

async function managerDeleteEntry(entry: VersionGeneratorEntry): Promise<void> {
  const session = managerState;
  if (!session || session.busy) {
    return;
  }
  const ok = window.confirm('从版本库删除生成器？\n\n' + entry.name + '（' + entry.id + '）\n'
    + entry.bundleHash + '\n\n包将移入隔离区。缺少快照的世界可能需要先恢复这个包。继续？');
  if (!ok) {
    return;
  }
  session.busy = true;
  try {
    const result = await window.glab.managerDelete(session.token, entry.id, entry.bundleHash);
    if (managerState !== session) return;
    session.entries = result.entries;
    renderManager();
    byId('manager-status').textContent = '隔离位置：' + result.removed
      + '。恢复时把此目录移回 generatorlab/packages/' + entry.id + '/' + entry.bundleHash + '。';
    setStatus('已移至隔离区：' + entry.id, 'ok');
  } catch (error) {
    if (managerState !== session) return;
    byId('manager-status').textContent = '删除失败：' + shortError(error);
  } finally {
    session.busy = false;
  }
}

async function managerAddCurrent(): Promise<void> {
  const session = managerState;
  if (!session || session.busy) {
    return;
  }
  const project = activeTab === 'author' ? authorProject() : current;
  if (!project) {
    byId('manager-status').textContent = '当前没有可添加的生成器：请先在调参/模板中打开实例，或到编写页准备项目。';
    return;
  }
  byId('manager-status').textContent = '正在编译并添加到版本…';
  session.busy = true;
  try {
    const result = await window.glab.managerAdd(project, session.token);
    if (managerState !== session) return;
    session.entries = result.entries ?? session.entries;
    renderManager();
    byId('manager-status').textContent = '已添加 ' + (result.id ?? '生成器')
      + (result.mode === 'h1'
        ? ('（H1' + (result.patchedNow ? '，本次补丁了 jar' : '，已有补丁未重打') + '）')
        : '（独立 Fabric，runtime 已就绪）');
    setStatus('已添加生成器到版本库：' + (result.id ?? ''), 'ok');
  } catch (error) {
    if (managerState !== session) return;
    byId('manager-status').textContent = '添加失败：' + shortError(error);
  } finally {
    session.busy = false;
  }
}

interface NodeParamSpec {
  key: string;
  type: 'double' | 'int';
  defaultValue: number;
  min?: number;
  max?: number;
}

interface NodeTypeSpec {
  label: string;
  inputs: string[];
  params: NodeParamSpec[];
}

const NOISE_PARAMS: NodeParamSpec[] = [
  { key: 'seedSalt', type: 'int', defaultValue: 0 },
  { key: 'octaves', type: 'int', defaultValue: 4, min: 1, max: 16 },
  { key: 'persistence', type: 'double', defaultValue: 0.5, min: 0.01, max: 1 },
  { key: 'lacunarity', type: 'double', defaultValue: 2, min: 1, max: 4 },
];

const NODE_SPECS: Record<string, NodeTypeSpec> = {
  x: { label: 'x', inputs: [], params: [] },
  y: { label: 'y', inputs: [], params: [] },
  z: { label: 'z', inputs: [], params: [] },
  const: { label: 'const', inputs: [], params: [{ key: 'value', type: 'double', defaultValue: 0 }] },
  add: { label: 'add', inputs: ['a', 'b'], params: [] },
  sub: { label: 'sub', inputs: ['a', 'b'], params: [] },
  mul: { label: 'mul', inputs: ['a', 'b'], params: [] },
  div: { label: 'div', inputs: ['a', 'b'], params: [] },
  min: { label: 'min', inputs: ['a', 'b'], params: [] },
  max: { label: 'max', inputs: ['a', 'b'], params: [] },
  abs: { label: 'abs', inputs: ['a'], params: [] },
  neg: { label: 'neg', inputs: ['a'], params: [] },
  clamp: { label: 'clamp', inputs: ['a', 'min', 'max'], params: [] },
  lerp: { label: 'lerp', inputs: ['a', 'b', 't'], params: [] },
  'noise.fbm': { label: 'noise.fbm', inputs: ['x', 'y', 'z'], params: NOISE_PARAMS },
  'noise.ridged': { label: 'noise.ridged', inputs: ['x', 'y', 'z'], params: NOISE_PARAMS },
  output: { label: 'output', inputs: ['value'], params: [] },
};

function fullError(error: unknown): string {
  const message = error instanceof Error ? error.message : String(error);
  return message.replace(/^Error invoking remote method '[^']+':\s*(Error:\s*)?/, '');
}

function authorProject(): GraphProject | JavaDocument | null {
  return authorMode === 'graph' ? authorGraph : authorJava;
}

function javaEntryPath(doc: JavaDocument): string {
  return doc.source.entryClass.replace(/\./g, '/') + '.java';
}

const JAVA_KEYWORDS = 'abstract|assert|break|case|catch|class|continue|default|do|else|enum|extends|final|finally|for|goto|if|implements|import|instanceof|interface|native|new|package|private|protected|public|return|static|strictfp|super|switch|synchronized|this|throw|throws|transient|try|volatile|while|record|sealed|permits';
const JAVA_TYPES = 'boolean|byte|char|double|float|int|long|short|void|String|BigDecimal|BigInteger|Object|Math|StrictMath|List|Map|Set|ConcurrentHashMap|ExactGradientNoise|ExactMath|DensityGenerator|SamplePoint|Long|Integer|Double|Float|Boolean';
const JAVA_TOKEN = new RegExp(
  '(\\/\\/[^\\n]*|\\/\\*[\\s\\S]*?\\*\\/)'
  + '|("(?:\\\\.|[^"\\\\])*"|\'(?:\\\\.|[^\'\\\\])*\')'
  + '|(@[A-Za-z_$][\\w$]*)'
  + '|(\\b(?:' + JAVA_KEYWORDS + ')\\b)'
  + '|(\\b(?:' + JAVA_TYPES + ')\\b)'
  + '|(\\b\\d[\\d_]*(?:\\.[\\d_]*)?(?:[eE][+-]?\\d+)?[fFdDlL]?\\b)',
  'g',
);

function escapeHtmlText(text: string): string {
  return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}

function highlightJava(source: string): string {
  let out = '';
  let last = 0;
  JAVA_TOKEN.lastIndex = 0;
  let match: RegExpExecArray | null;
  while ((match = JAVA_TOKEN.exec(source))) {
    out += escapeHtmlText(source.slice(last, match.index));
    const token = match[0];
    const kind = match[1] ? 'tok-comment' : match[2] ? 'tok-string' : match[3] ? 'tok-annotation'
      : match[4] ? 'tok-keyword' : match[5] ? 'tok-type' : 'tok-number';
    out += '<span class="' + kind + '">' + escapeHtmlText(token) + '</span>';
    last = JAVA_TOKEN.lastIndex;
  }
  return out + escapeHtmlText(source.slice(last));
}

function syncCodeEditorScroll(prefix: string): void {
  const textarea = byId<HTMLTextAreaElement>(prefix + '-source');
  const highlight = byId<HTMLElement>(prefix + '-highlight');
  highlight.scrollTop = textarea.scrollTop;
  highlight.scrollLeft = textarea.scrollLeft;
  byId<HTMLElement>(prefix + '-gutter').scrollTop = textarea.scrollTop;
}

function updateCodeEditorView(prefix: string): void {
  const textarea = byId<HTMLTextAreaElement>(prefix + '-source');
  const text = textarea.value;
  byId<HTMLElement>(prefix + '-highlight').innerHTML = highlightJava(text);
  const lineCount = text.split('\n').length;
  byId<HTMLElement>(prefix + '-gutter').textContent = Array.from({ length: lineCount }, (_, index) => String(index + 1)).join('\n');
  syncCodeEditorScroll(prefix);
}

function syncJavaEditorScroll(): void {
  syncCodeEditorScroll('java');
}

function updateJavaEditorView(): void {
  updateCodeEditorView('java');
}

async function ensureAuthorLoaded(): Promise<void> {
  if (authorGraph) {
    return;
  }
  try {
    const example = await window.glab.example('graph');
    if (example.schema !== 'generatorlab.graph/1') {
      throw new Error('示例不是 generatorlab.graph/1');
    }
    authorGraph = example as GraphProject;
    graphViewNeedsFit = true;
    if (activeTab === 'author') {
      renderAuthor();
      scheduleAuthorPreview(80);
    }
  } catch (error) {
    setStatus('载入 Author 示例失败：' + shortError(error), 'err');
  }
}

function wireAuthorEvents(): void {
  byId<HTMLButtonElement>('author-mode-graph').addEventListener('click', () => {
    authorMode = 'graph';
    renderAuthor();
    scheduleAuthorPreview(80);
  });
  byId<HTMLButtonElement>('author-mode-java').addEventListener('click', () => requestAuthorMode('java'));
  byId<HTMLButtonElement>('author-load-example').addEventListener('click', () => void loadAuthorExample());
  byId<HTMLButtonElement>('author-save').addEventListener('click', () => void saveAuthor());
  byId<HTMLButtonElement>('author-compile').addEventListener('click', () => void compileAuthor());
  byId<HTMLButtonElement>('author-install').addEventListener('click', () => void installAuthor());
  byId<HTMLButtonElement>('author-export').addEventListener('click', () => void exportProject());
  byId<HTMLSelectElement>('author-precision').addEventListener('change', () => {
    if (authorGraph && authorMode === 'graph') {
      authorGraph.precision = byId<HTMLSelectElement>('author-precision').value as 'portable' | 'exact';
      scheduleAuthorPreview(80);
    }
  });
  byId<HTMLButtonElement>('java-check').addEventListener('click', () => void compileAuthor());
  byId<HTMLInputElement>('author-name').addEventListener('input', () => {
    const project = authorProject();
    if (project) {
      project.name = byId<HTMLInputElement>('author-name').value;
      scheduleAuthorPreview(450);
    }
  });
  byId<HTMLInputElement>('author-id').addEventListener('input', () => {
    const project = authorProject();
    const input = byId<HTMLInputElement>('author-id');
    if (!project) {
      return;
    }
    const ok = /^[a-z][a-z0-9_]{1,31}$/.test(input.value);
    input.classList.toggle('invalid', !ok);
    if (ok) {
      project.id = input.value;
      scheduleAuthorPreview(450);
    } else {
      setStatus('ID 必须匹配 [a-z][a-z0-9_]{1,31}', 'err');
    }
  });
  byId<HTMLTextAreaElement>('java-source').addEventListener('input', () => {
    if (!authorJava) {
      return;
    }
    authorJava.source.files[javaEntryPath(authorJava)] = byId<HTMLTextAreaElement>('java-source').value;
    updateJavaEditorView();
    const diagnostics = byId('java-diagnostics');
    diagnostics.className = 'diagnostics';
    diagnostics.textContent = '正在编译…';
    scheduleAuthorPreview(650);
  });
  byId<HTMLTextAreaElement>('java-source').addEventListener('scroll', syncJavaEditorScroll);
  byId<HTMLTextAreaElement>('java-source').addEventListener('keydown', (event) => {
    if (event.key !== 'Tab') {
      return;
    }
    event.preventDefault();
    const textarea = event.currentTarget as HTMLTextAreaElement;
    const start = textarea.selectionStart;
    const end = textarea.selectionEnd;
    textarea.setRangeText('    ', start, end, 'end');
    textarea.dispatchEvent(new Event('input', { bubbles: true }));
  });
  const check = byId<HTMLInputElement>('java-warning-check');
  const ok = byId<HTMLButtonElement>('java-warning-ok');
  check.addEventListener('change', () => {
    ok.disabled = !check.checked;
  });
  ok.addEventListener('click', () => {
    byId('java-warning').classList.add('hidden');
    javaWarningAcknowledged = true;
    const action = pendingJavaAction;
    pendingJavaAction = null;
    if (action) {
      action();
    }
  });
  byId<HTMLButtonElement>('java-warning-cancel').addEventListener('click', () => {
    byId('java-warning').classList.add('hidden');
    pendingJavaAction = null;
    renderAuthor();
  });
  buildGraphPalette();
  wireGraphViewport();
  wireGraphPorts();
}

function showJavaWarning(after: () => void): void {
  pendingJavaAction = after;
  byId<HTMLInputElement>('java-warning-check').checked = false;
  byId<HTMLButtonElement>('java-warning-ok').disabled = true;
  byId('java-warning').classList.remove('hidden');
}

function requestAuthorMode(mode: AuthorMode): void {
  if (mode === 'java' && !javaWarningAcknowledged) {
    showJavaWarning(() => void applyAuthorMode('java'));
    return;
  }
  void applyAuthorMode(mode);
}

async function applyAuthorMode(mode: AuthorMode): Promise<void> {
  authorMode = mode;
  if (mode === 'java' && !authorJava) {
    try {
      const example = await window.glab.example('java');
      if (example.schema !== 'generatorlab.document/1') {
        throw new Error('Java 示例不是 generatorlab.document/1');
      }
      authorJava = example as JavaDocument;
      authorFilePath = null;
    } catch (error) {
      setStatus('载入 Java 示例失败：' + shortError(error), 'err');
      return;
    }
  }
  renderAuthor();
  scheduleAuthorPreview(80);
}

function renderAuthor(): void {
  if (activeTab !== 'author') {
    return;
  }
  byId('author-mode-graph').classList.toggle('active', authorMode === 'graph');
  byId('author-mode-java').classList.toggle('active', authorMode === 'java');
  const project = authorProject();
  if (project) {
    byId<HTMLInputElement>('author-name').value = project.name;
    byId<HTMLInputElement>('author-id').value = project.id;
    byId<HTMLInputElement>('author-id').classList.remove('invalid');
    const precision = byId<HTMLSelectElement>('author-precision');
    precision.disabled = authorMode !== 'graph';
    precision.value = authorGraph?.precision ?? 'portable';
  }
  byId('graph-view').classList.toggle('hidden', authorMode !== 'graph');
  byId('java-view').classList.toggle('hidden', authorMode !== 'java');
  if (authorMode === 'graph' && authorGraph) {
    renderGraph();
  } else if (authorMode === 'java' && authorJava) {
    renderJavaEditor();
  }
}

function renderJavaEditor(): void {
  if (!authorJava) {
    return;
  }
  const path = javaEntryPath(authorJava);
  const text = authorJava.source.files[path] ?? Object.values(authorJava.source.files)[0] ?? '';
  byId<HTMLTextAreaElement>('java-source').value = text;
  updateJavaEditorView();
  byId('java-info').textContent = 'entryClass=' + authorJava.source.entryClass + ' · '
    + Object.keys(authorJava.source.files).length + ' file(s) · apiVersion=' + authorJava.apiVersion;
  const diagnostics = byId('java-diagnostics');
  diagnostics.className = 'diagnostics';
  diagnostics.textContent = '只针对兼容层 API 编写；源码未沙箱，只运行你信任的代码。';
}

async function loadAuthorExample(): Promise<void> {
  try {
    if (authorMode === 'graph') {
      const example = await window.glab.example('graph');
      authorGraph = example as GraphProject;
      selectedNodeId = null;
      authorFilePath = null;
      graphViewNeedsFit = true;
    } else {
      const example = await window.glab.example('java');
      authorJava = example as JavaDocument;
      authorFilePath = null;
    }
    renderAuthor();
    scheduleAuthorPreview(80);
    setStatus('已载入 Author 示例', 'ok');
  } catch (error) {
    setStatus('载入示例失败：' + shortError(error), 'err');
  }
}

async function promoteCurrent(): Promise<void> {
  if (!current) {
    setStatus('先用 Tune 或 Template 打开/新建一个实例', 'err');
    return;
  }
  setStatus('正在物化为 Java 源码生成器…', 'busy');
  try {
    const document = await window.glab.materialize(clone(current));
    authorJava = document;
    authorFilePath = null;
    setActiveTab('author', false);
    requestAuthorMode('java');
    setStatus('已升层为 Java 生成器文档（手写归属）；修改后请保存或安装到世界', 'ok');
  } catch (error) {
    setStatus('升层失败：' + shortError(error), 'err');
  }
}

async function saveAuthor(): Promise<void> {
  const project = authorProject();
  if (!project) {
    return;
  }
  try {
    const result = await window.glab.saveInstance(project as unknown as Instance, authorFilePath);
    if (result.canceled) {
      return;
    }
    authorFilePath = result.filePath ?? null;
    setStatus('已保存项目：' + (result.filePath ?? ''), 'ok');
  } catch (error) {
    setStatus('保存失败：' + shortError(error), 'err');
  }
}

async function compileAuthor(): Promise<void> {
  const project = authorProject();
  if (!project) {
    return;
  }
  setStatus('正在编译检查…', 'busy');
  try {
    const result = await window.glab.compile(project);
    const message = '编译成功 · documentHash=' + result.manifest.documentHash + ' · bundleHash='
      + result.manifest.bundleHash + ' · ' + Object.keys(result.manifest.classHashes).length + ' class';
    setStatus(message, 'ok');
    if (authorMode === 'java') {
      const diagnostics = byId('java-diagnostics');
      diagnostics.className = 'diagnostics ok';
      diagnostics.textContent = message;
    }
  } catch (error) {
    const message = fullError(error);
    setStatus('编译失败：' + shortError(error), 'err');
    if (authorMode === 'java') {
      const diagnostics = byId('java-diagnostics');
      diagnostics.className = 'diagnostics error';
      diagnostics.textContent = message;
    }
  }
}

async function installAuthor(): Promise<void> {
  const project = authorProject();
  if (!project) {
    return;
  }
  await installProject(project);
}

async function exportProject(): Promise<void> {
  const project = activeTab === 'author' ? authorProject() : current;
  if (!project) {
    setStatus('没有可导出的生成器：先打开/新建一个实例或 Author 项目', 'err');
    return;
  }
  setStatus('正在编译并导出独立 Fabric 模组…', 'busy');
  try {
    const result = await window.glab.exportMod(project);
    if (result.canceled) {
      setStatus('已取消导出');
      return;
    }
    setStatus('已导出独立模组：' + (result.filePath ?? ''), 'ok');
  } catch (error) {
    setStatus('导出失败：' + shortError(error), 'err');
  }
}

function scheduleAuthorPreview(delay = 400): void {
  if (activeTab !== 'author' || !authorProject()) {
    return;
  }
  window.clearTimeout(authorPreviewTimer);
  authorPreviewTimer = window.setTimeout(() => void runAuthorPreview(), delay);
}

async function runAuthorPreview(): Promise<void> {
  const project = authorProject();
  if (!project) {
    return;
  }
  const seq = ++authorPreviewSeq;
  byId('author-preview-meta').textContent = '正在编译并计算预览…';
  try {
    const viewAtRequest = { ...view };
    const result = await window.glab.preview(clone(project), viewAtRequest);
    if (seq !== authorPreviewSeq) {
      return;
    }
    authorLastPreview = { xy: result.xy, xz: result.xz, view: viewAtRequest };
    drawPreview('xy', result.xy, 'author-');
    drawPreview('xz', result.xz, 'author-');
    byId('author-preview-meta').textContent = '预览就绪 · ' + result.xy.id + ' · '
      + result.xy.documentHash.slice(0, 12) + '… · 种子 ' + viewAtRequest.seed;
    byId('author-xy-readout').textContent = '把鼠标移到图上读取密度';
    byId('author-xz-readout').textContent = '把鼠标移到图上读取密度';
    setStatus('Author 预览就绪 · ' + result.xy.documentHash.slice(0, 12) + '…', 'ok');
    if (authorMode === 'java') {
      const diagnostics = byId('java-diagnostics');
      diagnostics.className = 'diagnostics ok';
      diagnostics.textContent = '编译成功 · documentHash=' + result.xy.documentHash;
    }
  } catch (error) {
    if (seq !== authorPreviewSeq) {
      return;
    }
    const message = fullError(error);
    byId('author-preview-meta').textContent = '编译/预览失败';
    setStatus('Author 编译失败：' + shortError(error), 'err');
    if (authorMode === 'java') {
      const diagnostics = byId('java-diagnostics');
      diagnostics.className = 'diagnostics error';
      diagnostics.textContent = message;
    }
  }
}

function setupAuthorHover(orientation: 'xy' | 'xz'): void {
  const canvas = byId<HTMLCanvasElement>('author-canvas-' + orientation);
  canvas.addEventListener('mousemove', (event) => {
    if (!authorLastPreview) {
      return;
    }
    const data = authorLastPreview[orientation];
    const rect = canvas.getBoundingClientRect();
    const column = Math.min(data.width - 1,
      Math.max(0, Math.floor((event.clientX - rect.left) / rect.width * data.width)));
    const displayRow = Math.min(data.height - 1,
      Math.max(0, Math.floor((event.clientY - rect.top) / rect.height * data.height)));
    const row = orientation === 'xy' ? data.height - 1 - displayRow : displayRow;
    const value = data.values[row * data.width + column];
    const currentView = authorLastPreview.view;
    let x: string;
    let y: string;
    let z: string;
    if (orientation === 'xy') {
      x = bigAdd(currentView.xOrigin, column * data.step);
      y = bigAdd(currentView.verticalBottomY, row * data.step);
      z = currentView.zOrigin;
    } else {
      x = bigAdd(currentView.xOrigin, column * data.step);
      y = currentView.sliceY;
      z = bigAdd(currentView.zOrigin, row * data.step);
    }
    byId('author-' + orientation + '-readout').textContent = '密度='
      + (value === null ? 'NaN' : value.toFixed(4)) + '  @ (' + x + ', ' + y + ', ' + z + ')';
  });
  canvas.addEventListener('mouseleave', () => {
    byId('author-' + orientation + '-readout').textContent = '把鼠标移到图上读取密度';
  });
}

function buildGraphPalette(): void {
  const palette = byId('graph-palette');
  palette.innerHTML = '';
  for (const type of Object.keys(NODE_SPECS)) {
    const button = document.createElement('button');
    button.className = 'palette-btn';
    button.textContent = '+ ' + type;
    button.title = '添加节点 ' + type;
    button.addEventListener('click', () => addGraphNode(type));
    palette.appendChild(button);
  }
}

function uniqueNodeId(graph: GraphProject, type: string): string {
  let base = type.replace(/[^A-Za-z0-9_]/g, '_');
  if (!/^[A-Za-z_]/.test(base)) {
    base = 'n_' + base;
  }
  for (let i = 1; i < 1000; i++) {
    const candidate = (base + '_' + i).slice(0, 32);
    if (!graph.nodes.some((node) => node.id === candidate)) {
      return candidate;
    }
  }
  throw new Error('cannot allocate node id');
}

function suggestSource(graph: GraphProject, inputName: string, selfId: string): string {
  const candidates = graph.nodes.filter((node) => node.id !== selfId && node.type !== 'output');
  if (inputName === 'x' || inputName === 'y' || inputName === 'z') {
    const direct = candidates.find((node) => node.id === inputName || node.type === inputName);
    if (direct) {
      return direct.id;
    }
  }
  if (candidates.length > 0) {
    return candidates[candidates.length - 1].id;
  }
  return '';
}

function addGraphNode(type: string): void {
  if (!authorGraph) {
    return;
  }
  const spec = NODE_SPECS[type];
  if (!spec) {
    return;
  }
  if (type === 'output' && authorGraph.nodes.some((node) => node.type === 'output')) {
    setStatus('节点图只能有一个 output 节点', 'err');
    return;
  }
  const graph = authorGraph;
  const id = uniqueNodeId(graph, type);
  const inputs: Record<string, string> = {};
  for (const inputName of spec.inputs) {
    inputs[inputName] = suggestSource(graph, inputName, id);
  }
  const params: Record<string, number> = {};
  for (const parameter of spec.params) {
    params[parameter.key] = parameter.defaultValue;
  }
  const index = graph.nodes.length;
  const node: GraphNode = {
    id,
    type,
    inputs,
    params,
    x: 40 + (index % 4) * 205,
    y: 420 + Math.floor(index / 4) * 110,
  };
  graph.nodes.push(node);
  selectedNodeId = id;
  renderGraph();
  scheduleAuthorPreview(120);
}

function deleteGraphNode(id: string): void {
  if (!authorGraph) {
    return;
  }
  authorGraph.nodes = authorGraph.nodes.filter((node) => node.id !== id);
  for (const node of authorGraph.nodes) {
    if (!node.inputs) {
      continue;
    }
    for (const key of Object.keys(node.inputs)) {
      if (node.inputs[key] === id) {
        node.inputs[key] = '';
      }
    }
  }
  if (selectedNodeId === id) {
    selectedNodeId = null;
  }
  renderGraph();
  scheduleAuthorPreview(120);
}

function applyGraphViewport(): void {
  const world = byId<HTMLElement>('graph-world');
  world.style.transform = 'translate(' + graphView.x + 'px, ' + graphView.y + 'px) scale(' + graphView.zoom + ')';
  const label = byId<HTMLElement>('graph-zoom-label');
  if (label) {
    label.textContent = Math.round(graphView.zoom * 100) + '%';
  }
}

function zoomGraphAt(screenX: number, screenY: number, factor: number): void {
  const oldZoom = graphView.zoom;
  const nextZoom = Math.min(2.6, Math.max(0.3, oldZoom * factor));
  if (nextZoom === oldZoom) {
    return;
  }
  const worldX = (screenX - graphView.x) / oldZoom;
  const worldY = (screenY - graphView.y) / oldZoom;
  graphView.zoom = nextZoom;
  graphView.x = screenX - worldX * nextZoom;
  graphView.y = screenY - worldY * nextZoom;
  applyGraphViewport();
}

function zoomGraphCenter(factor: number): void {
  const wrap = byId<HTMLElement>('graph-viewport');
  zoomGraphAt(wrap.clientWidth / 2, wrap.clientHeight / 2, factor);
}

function fitGraphView(): void {
  const graph = authorGraph;
  const wrap = byId<HTMLElement>('graph-viewport');
  if (!graph) {
    return;
  }
  if (graph.nodes.length === 0) {
    graphView.x = 20;
    graphView.y = 20;
    graphView.zoom = 1;
    applyGraphViewport();
    return;
  }
  let minX = Infinity;
  let minY = Infinity;
  let maxX = -Infinity;
  let maxY = -Infinity;
  for (const node of graph.nodes) {
    const x = node.x ?? 0;
    const y = node.y ?? 0;
    minX = Math.min(minX, x);
    minY = Math.min(minY, y);
    maxX = Math.max(maxX, x + 174);
    maxY = Math.max(maxY, y + 96);
  }
  const width = Math.max(1, wrap.clientWidth || 800);
  const height = Math.max(1, wrap.clientHeight || 500);
  const padding = 26;
  const zoom = Math.max(0.3, Math.min(1.12,
    Math.min((width - padding * 2) / (maxX - minX), (height - padding * 2) / (maxY - minY))));
  graphView.zoom = zoom;
  graphView.x = (width - (maxX - minX) * zoom) / 2 - minX * zoom;
  graphView.y = (height - (maxY - minY) * zoom) / 2 - minY * zoom;
  applyGraphViewport();
}

function wireGraphViewport(): void {
  const wrap = byId<HTMLElement>('graph-viewport');
  wrap.addEventListener('mousedown', (event) => {
    if ((event.button !== 0 && event.button !== 1) || event.target instanceof Element
      && (event.target.closest('.gnode') || event.target.closest('.graph-hud'))) {
      return;
    }
    event.preventDefault();
    const startX = event.clientX;
    const startY = event.clientY;
    const originalX = graphView.x;
    const originalY = graphView.y;
    let moved = false;
    wrap.classList.add('panning');
    const move = (moveEvent: MouseEvent): void => {
      if (Math.abs(moveEvent.clientX - startX) + Math.abs(moveEvent.clientY - startY) > 2) {
        moved = true;
      }
      graphView.x = originalX + moveEvent.clientX - startX;
      graphView.y = originalY + moveEvent.clientY - startY;
      applyGraphViewport();
    };
    const up = (): void => {
      window.removeEventListener('mousemove', move);
      window.removeEventListener('mouseup', up);
      wrap.classList.remove('panning');
      if (!moved && selectedNodeId) {
        selectedNodeId = null;
        renderGraph();
      }
    };
    window.addEventListener('mousemove', move);
    window.addEventListener('mouseup', up);
  });
  wrap.addEventListener('wheel', (event) => {
    if (event.target instanceof Element && event.target.closest('.graph-hud')) {
      return;
    }
    event.preventDefault();
    const rect = wrap.getBoundingClientRect();
    zoomGraphAt(event.clientX - rect.left, event.clientY - rect.top, Math.exp(-event.deltaY * 0.0012));
  }, { passive: false });
  byId<HTMLButtonElement>('graph-zoom-in').addEventListener('click', () => zoomGraphCenter(1.2));
  byId<HTMLButtonElement>('graph-zoom-out').addEventListener('click', () => zoomGraphCenter(1 / 1.2));
  byId<HTMLButtonElement>('graph-fit').addEventListener('click', () => fitGraphView());
  byId<HTMLButtonElement>('graph-reset-view').addEventListener('click', () => {
    graphView.x = 20;
    graphView.y = 20;
    graphView.zoom = 1;
    applyGraphViewport();
  });
}

function graphPortCenter(port: Element): { x: number; y: number } {
  const world = byId<HTMLElement>('graph-world').getBoundingClientRect();
  const rect = port.getBoundingClientRect();
  return {
    x: (rect.left + rect.width / 2 - world.left) / graphView.zoom,
    y: (rect.top + rect.height / 2 - world.top) / graphView.zoom,
  };
}

function wireCurve(from: { x: number; y: number }, to: { x: number; y: number }): string {
  const curve = Math.max(30, Math.abs(to.x - from.x) * 0.45);
  return 'M ' + from.x + ' ' + from.y + ' C ' + (from.x + curve) + ' ' + from.y + ', '
    + (to.x - curve) + ' ' + to.y + ', ' + to.x + ' ' + to.y;
}

function wireGraphPorts(): void {
  const canvas = byId<HTMLElement>('graph-canvas');
  canvas.addEventListener('mousedown', (event) => {
    const target = event.target instanceof Element ? event.target.closest('.gport') : null;
    if (!(target instanceof HTMLElement)) {
      return;
    }
    event.preventDefault();
    event.stopPropagation();
    const startNodeId = target.dataset.node ?? '';
    const startKind = target.dataset.kind ?? '';
    const startInput = target.dataset.input ?? '';
    if (!startNodeId || !startKind || !authorGraph) {
      return;
    }
    const graph = authorGraph;
    const source = graph.nodes.find((node) => node.id === startNodeId);
    if (!source) {
      return;
    }
    const start = graphPortCenter(target);
    const svg = byId<SVGSVGElement>('graph-edges');
    const temporary = document.createElementNS('http://www.w3.org/2000/svg', 'path');
    temporary.setAttribute('fill', 'none');
    temporary.setAttribute('stroke', '#e6a45c');
    temporary.setAttribute('stroke-width', '2');
    temporary.setAttribute('stroke-dasharray', '5 4');
    temporary.setAttribute('d', wireCurve(start, start));
    svg.appendChild(temporary);
    document.body.classList.add('wiring-port');
    const move = (moveEvent: MouseEvent): void => {
      const world = byId<HTMLElement>('graph-world').getBoundingClientRect();
      const pointer = {
        x: (moveEvent.clientX - world.left) / graphView.zoom,
        y: (moveEvent.clientY - world.top) / graphView.zoom,
      };
      temporary.setAttribute('d', startKind === 'out' ? wireCurve(start, pointer) : wireCurve(pointer, start));
    };
    const up = (upEvent: MouseEvent): void => {
      document.removeEventListener('mousemove', move);
      document.removeEventListener('mouseup', up);
      temporary.remove();
      document.body.classList.remove('wiring-port');
      const drop = document.elementFromPoint(upEvent.clientX, upEvent.clientY);
      const port = drop instanceof Element ? drop.closest('.gport') : null;
      const dropNodeId = port instanceof HTMLElement ? port.dataset.node ?? '' : '';
      const dropKind = port instanceof HTMLElement ? port.dataset.kind ?? '' : '';
      const dropInput = port instanceof HTMLElement ? port.dataset.input ?? '' : '';
      let changed = false;
      if (startKind === 'out' && dropKind === 'in' && dropNodeId && dropNodeId !== startNodeId) {
        const targetNode = graph.nodes.find((node) => node.id === dropNodeId);
        if (targetNode) {
          targetNode.inputs ??= {};
          targetNode.inputs[dropInput] = startNodeId;
          changed = true;
        }
      } else if (startKind === 'in' && dropKind === 'out' && dropNodeId && dropNodeId !== startNodeId) {
        source.inputs ??= {};
        source.inputs[startInput] = dropNodeId;
        changed = true;
      } else if (startKind === 'in' && !port) {
        source.inputs ??= {};
        if (source.inputs[startInput]) {
          source.inputs[startInput] = '';
          changed = true;
        }
      }
      if (changed) {
        renderGraph();
        scheduleAuthorPreview(120);
        setStatus('已连接 ' + startNodeId + (startKind === 'out' ? ' → ' : ' ← ')
          + (dropNodeId || (startKind === 'in' ? '断开' : '—')), 'ok');
      }
    };
    document.addEventListener('mousemove', move);
    document.addEventListener('mouseup', up);
  });
}

function renderGraph(): void {
  if (!authorGraph) {
    return;
  }
  const graph = authorGraph;
  const canvas = byId<HTMLDivElement>('graph-canvas');
  canvas.innerHTML = '';
  let index = 0;
  for (const node of graph.nodes) {
    if (typeof node.x !== 'number' || !Number.isFinite(node.x)) {
      node.x = 20 + (index % 4) * 205;
    }
    if (typeof node.y !== 'number' || !Number.isFinite(node.y)) {
      node.y = 20 + Math.floor(index / 4) * 105;
    }
    index++;
  }
  for (const node of graph.nodes) {
    const spec = NODE_SPECS[node.type] ?? { label: node.type, inputs: [], params: [] };
    const div = document.createElement('div');
    div.className = 'gnode' + (node.id === selectedNodeId ? ' selected' : '');
    div.dataset.id = node.id;
    div.style.left = String(node.x ?? 0) + 'px';
    div.style.top = String(node.y ?? 0) + 'px';
    const head = document.createElement('div');
    head.className = 'ghead';
    const gid = document.createElement('span');
    gid.className = 'gid';
    gid.textContent = node.id;
    const del = document.createElement('button');
    del.className = 'gdel';
    del.textContent = '×';
    del.title = '删除节点';
    del.addEventListener('click', (event) => {
      event.stopPropagation();
      deleteGraphNode(node.id);
    });
    head.append(gid, del);
    const gtype = document.createElement('div');
    gtype.className = 'gtype';
    gtype.textContent = node.type;
    const gbody = document.createElement('div');
    gbody.className = 'gbody';
    if (spec.inputs.length === 0) {
      gbody.textContent = '输入：—';
    }
    for (const inputName of spec.inputs) {
      const row = document.createElement('div');
      row.className = 'gin';
      const inputPort = document.createElement('span');
      inputPort.className = 'gport in';
      inputPort.dataset.node = node.id;
      inputPort.dataset.kind = 'in';
      inputPort.dataset.input = inputName;
      inputPort.title = '拖动到输出端口连线；拖到空白处断开';
      const name = document.createElement('span');
      name.textContent = inputName;
      const source = document.createElement('em');
      source.textContent = node.inputs?.[inputName] || '—';
      row.append(inputPort, name, source);
      gbody.appendChild(row);
    }
    div.append(head, gtype, gbody);
    if (node.type !== 'output') {
      const outputPort = document.createElement('span');
      outputPort.className = 'gport out';
      outputPort.dataset.node = node.id;
      outputPort.dataset.kind = 'out';
      outputPort.title = '拖动到输入端口连线';
      div.appendChild(outputPort);
    }
    div.addEventListener('click', (event) => {
      event.stopPropagation();
      if (selectedNodeId !== node.id) {
        selectedNodeId = node.id;
        renderGraph();
      }
    });
    head.addEventListener('mousedown', (event) => {
      if ((event.target as HTMLElement).classList.contains('gdel')) {
        return;
      }
      event.preventDefault();
      const startX = event.clientX;
      const startY = event.clientY;
      const originalX = node.x ?? 0;
      const originalY = node.y ?? 0;
      const move = (moveEvent: MouseEvent): void => {
        node.x = originalX + (moveEvent.clientX - startX) / graphView.zoom;
        node.y = originalY + (moveEvent.clientY - startY) / graphView.zoom;
        div.style.left = String(node.x) + 'px';
        div.style.top = String(node.y) + 'px';
        drawGraphEdges();
      };
      const up = (): void => {
        document.removeEventListener('mousemove', move);
        document.removeEventListener('mouseup', up);
        if (selectedNodeId !== node.id) {
          selectedNodeId = node.id;
          renderGraphInspector();
        }
      };
      document.addEventListener('mousemove', move);
      document.addEventListener('mouseup', up);
    });
    canvas.appendChild(div);
  }
  applyGraphViewport();
  if (graphViewNeedsFit && byId<HTMLElement>('graph-viewport').clientWidth > 0) {
    graphViewNeedsFit = false;
    fitGraphView();
  }
  drawGraphEdges();
  renderGraphInspector();
  byId<HTMLInputElement>('author-name').value = graph.name;
  byId<HTMLInputElement>('author-id').value = graph.id;
  byId<HTMLSelectElement>('author-precision').value = graph.precision ?? 'portable';
}

function drawGraphEdges(): void {
  if (!authorGraph) {
    return;
  }
  const svg = byId<SVGSVGElement>('graph-edges');
  const canvas = byId<HTMLElement>('graph-canvas');
  while (svg.firstChild) {
    svg.removeChild(svg.firstChild);
  }
  svg.setAttribute('width', '1600');
  svg.setAttribute('height', '1000');
  const byIdMap = new Map(authorGraph.nodes.map((node) => [node.id, node]));
  for (const target of authorGraph.nodes) {
    const inputs = target.inputs ?? {};
    for (const [inputName, sourceId] of Object.entries(inputs)) {
      const source = byIdMap.get(sourceId);
      if (!source || !sourceId) {
        continue;
      }
      const fromNode = byIdMap.get(sourceId);
      const fromPort = canvas.querySelector('.gport[data-kind="out"][data-node="' + CSS.escape(sourceId) + '"]');
      const toPort = canvas.querySelector('.gport[data-kind="in"][data-node="' + CSS.escape(target.id)
        + '"][data-input="' + CSS.escape(inputName) + '"]');
      const from = fromPort ? graphPortCenter(fromPort)
        : { x: (fromNode?.x ?? 0) + 172, y: (fromNode?.y ?? 0) + 17 };
      const to = toPort ? graphPortCenter(toPort)
        : { x: target.x ?? 0, y: (target.y ?? 0) + 36 };
      const path = document.createElementNS('http://www.w3.org/2000/svg', 'path');
      path.setAttribute('d', wireCurve(from, to));
      path.setAttribute('fill', 'none');
      const connected = sourceId === selectedNodeId || target.id === selectedNodeId;
      path.setAttribute('stroke', connected ? '#e6a45c' : '#566c8d');
      path.setAttribute('stroke-width', connected ? '2' : '1.4');
      path.setAttribute('opacity', connected ? '1' : '0.8');
      svg.appendChild(path);
    }
  }
}

function renderGraphInspector(): void {
  const host = byId('graph-inspector');
  host.innerHTML = '';
  const graph = authorGraph;
  if (!graph) {
    return;
  }
  const node = graph.nodes.find((candidate) => candidate.id === selectedNodeId);
  if (!node) {
    const empty = document.createElement('div');
    empty.className = 'empty-inspector';
    empty.textContent = '点击节点可查看和编辑参数。拖动节点右侧圆点到目标的输入端口即可连线；把输入端口拖到空白处可断开。';
    host.appendChild(empty);
    return;
  }
  const spec = NODE_SPECS[node.type] ?? { label: node.type, inputs: [], params: [] };
  const heading = document.createElement('h3');
  heading.textContent = node.id + '  ·  ' + node.type;
  host.appendChild(heading);
  if (!node.inputs) {
    node.inputs = {};
  }
  if (!node.params) {
    node.params = {};
  }
  for (const inputName of spec.inputs) {
    const label = document.createElement('label');
    label.textContent = '输入 ' + inputName;
    const select = document.createElement('select');
    const placeholder = document.createElement('option');
    placeholder.value = '';
    placeholder.textContent = '— 请选择 —';
    select.appendChild(placeholder);
    for (const candidate of graph.nodes) {
      if (candidate.id === node.id) {
        continue;
      }
      const option = document.createElement('option');
      option.value = candidate.id;
      option.textContent = candidate.id + ' (' + candidate.type + ')';
      select.appendChild(option);
    }
    select.value = node.inputs[inputName] ?? '';
    select.addEventListener('change', () => {
      node.inputs![inputName] = select.value;
      renderGraph();
      scheduleAuthorPreview(120);
    });
    label.appendChild(select);
    host.appendChild(label);
  }
  for (const parameter of spec.params) {
    const label = document.createElement('label');
    label.textContent = parameter.key;
    const input = document.createElement('input');
    input.type = 'number';
    input.step = parameter.type === 'int' ? '1' : 'any';
    if (parameter.min !== undefined) {
      input.min = String(parameter.min);
    }
    if (parameter.max !== undefined) {
      input.max = String(parameter.max);
    }
    input.value = String(node.params[parameter.key] ?? parameter.defaultValue);
    input.addEventListener('input', () => {
      const value = Number(input.value);
      const valid = input.value.trim() !== '' && Number.isFinite(value)
        && (parameter.min === undefined || value >= parameter.min)
        && (parameter.max === undefined || value <= parameter.max)
        && (parameter.type !== 'int' || Number.isInteger(value));
      input.classList.toggle('invalid', !valid);
      if (valid) {
        node.params![parameter.key] = value;
        scheduleAuthorPreview(200);
      }
    });
    label.appendChild(input);
    host.appendChild(label);
  }
  const actions = document.createElement('div');
  actions.style.marginTop = '10px';
  const remove = document.createElement('button');
  remove.className = 'btn';
  remove.style.padding = '4px 9px';
  remove.style.fontSize = '11px';
  remove.textContent = '删除节点';
  remove.addEventListener('click', () => deleteGraphNode(node.id));
  actions.appendChild(remove);
  host.appendChild(actions);
}

window.addEventListener('DOMContentLoaded', () => {
  void init();
});
