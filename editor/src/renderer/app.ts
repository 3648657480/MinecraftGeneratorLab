type Tab = 'tune' | 'template' | 'author';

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
}

interface Instance {
  schema: string;
  template: string;
  templateVersion: number;
  id: string;
  name: string;
  description?: string;
  parameters: Record<string, number>;
}

interface PresetInfo {
  filePath: string;
  fileName: string;
  instance: Instance;
}

interface PreviewView {
  seed: number;
  xOrigin: number;
  zOrigin: number;
  verticalBottomY: number;
  sliceY: number;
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
  info(): Promise<{ name: string; version: string; rootDir: string }>;
  templates(): Promise<TemplateInfo[]>;
  presets(): Promise<PresetInfo[]>;
  preview(instance: Instance, view: PreviewView): Promise<{ xy: PreviewData; xz: PreviewData }>;
  saveInstance(instance: Instance, filePath: string | null): Promise<{ canceled: boolean; filePath?: string }>;
  openInstance(): Promise<{ canceled: boolean; filePath?: string; instance?: Instance }>;
  compile(instance: Instance): Promise<{ manifest: { id: string; documentHash: string; bundleHash: string; classHashes: Record<string, string> } }>;
  installWorld(instance: Instance): Promise<{ canceled: boolean; worldDir?: string; id?: string; documentHash?: string; bundleHash?: string }>;
}

interface Window {
  glab: GlabApi;
}

const byId = <T extends HTMLElement>(id: string): T => document.getElementById(id) as T;

let templates: TemplateInfo[] = [];
let presets: PresetInfo[] = [];
let activeTab: Tab = 'tune';
let current: Instance | null = null;
let currentFile: string | null = null;
let currentTemplate: TemplateInfo | null = null;
let selectedPresetId: string | null = null;
let previewTimer: number | undefined;
let previewSeq = 0;
let lastPreview: { xy: PreviewData; xz: PreviewData; view: PreviewView } | null = null;

const initialView: PreviewView = {
  seed: 1729,
  xOrigin: -80,
  zOrigin: -60,
  verticalBottomY: -16,
  sliceY: 64,
  width: 160,
  height: 120,
};
const view: PreviewView = { ...initialView };

function clone<T>(value: T): T {
  return JSON.parse(JSON.stringify(value)) as T;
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
  setupHover('xy');
  setupHover('xz');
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
}

function setActiveTab(tab: Tab, initial: boolean): void {
  activeTab = tab;
  document.querySelectorAll<HTMLButtonElement>('.tab').forEach((button) => {
    button.classList.toggle('active', button.dataset.tab === tab);
  });
  renderSidebar();
  if (tab === 'author') {
    byId('editor').classList.add('hidden');
    byId('empty').classList.add('hidden');
    byId('author-panel').classList.remove('hidden');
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
      const button = document.createElement('button');
      button.className = 'side-item';
      const name = document.createElement('span');
      name.className = 'name';
      name.textContent = template.name;
      const desc = document.createElement('span');
      desc.className = 'desc';
      desc.textContent = template.id + '@' + template.version + ' · ' + template.category
        + ' — ' + template.description.slice(0, 80);
      button.append(name, desc);
      button.addEventListener('click', () => newFromTemplate(template));
      list.appendChild(button);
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
  if (activeTab === 'template') {
    const note = document.createElement('p');
    note.className = 'hint';
    note.textContent = '新实例的 id 会以 my_ 开头；可在表单顶部修改。';
    actions.appendChild(note);
  }
}

function newFromTemplate(template: TemplateInfo): void {
  let id = 'my_' + template.id.replace(/\./g, '_');
  if (id.length > 32) {
    id = id.slice(0, 32);
  }
  const params: Record<string, number> = {};
  for (const spec of template.parameters) {
    params[spec.key] = spec.defaultValue;
  }
  current = {
    schema: 'generatorlab.instance/1',
    template: template.id,
    templateVersion: template.version,
    id,
    name: template.name,
    description: template.description,
    parameters: params,
  };
  currentFile = null;
  currentTemplate = template;
  selectedPresetId = null;
  renderEditor();
  schedulePreview(20);
  setStatus('已从模板新建：' + template.name, 'ok');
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
    current.template + '@' + current.templateVersion + ' · ' + currentTemplate.category;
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
  const fields: Array<[keyof PreviewView, string, string]> = [
    ['seed', '世界种子 (seed)', '1'],
    ['xOrigin', 'X 原点', '1'],
    ['zOrigin', 'Z 原点', '1'],
    ['verticalBottomY', 'X–Y 剖面底部 Y', '1'],
    ['sliceY', 'X–Z 切片高度 Y', '1'],
  ];
  for (const [key, labelText, step] of fields) {
    if (key === 'width' || key === 'height') {
      continue;
    }
    const label = document.createElement('label');
    label.textContent = labelText;
    const input = document.createElement('input');
    input.type = 'number';
    input.step = step;
    input.value = String(view[key]);
    input.addEventListener('input', () => {
      const value = Number(input.value);
      if (input.value.trim() === '' || !Number.isFinite(value)) {
        input.classList.add('invalid');
        return;
      }
      input.classList.remove('invalid');
      if (key === 'seed' || key === 'xOrigin' || key === 'zOrigin'
        || key === 'verticalBottomY' || key === 'sliceY') {
        view[key] = value;
        schedulePreview();
      }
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
    const result = await window.glab.preview(clone(current), { ...view });
    if (seq !== previewSeq) {
      return;
    }
    lastPreview = { xy: result.xy, xz: result.xz, view: { ...view } };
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

function drawPreview(orientation: 'xy' | 'xz', data: PreviewData): void {
  const canvas = byId<HTMLCanvasElement>('canvas-' + orientation);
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
    let x: number;
    let y: number;
    let z: number;
    if (orientation === 'xy') {
      x = currentView.xOrigin + column * data.step;
      y = currentView.verticalBottomY + row * data.step;
      z = currentView.zOrigin;
    } else {
      x = currentView.xOrigin + column * data.step;
      y = currentView.sliceY;
      z = currentView.zOrigin + row * data.step;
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

async function installCurrent(): Promise<void> {
  if (!current) {
    return;
  }
  const ok = window.confirm('把生成器安装到选中的 Minecraft 世界？\n\n'
    + '· 世界目录必须包含 level.dat\n'
    + '· 只影响之后新生成的区块，建议用新世界\n'
    + '· 已绑定到不同生成器构建的世界会被拒绝\n\n继续？');
  if (!ok) {
    return;
  }
  setStatus('正在编译并安装到世界…', 'busy');
  try {
    const result = await window.glab.installWorld(clone(current));
    if (result.canceled) {
      setStatus('已取消安装');
      return;
    }
    setStatus('已安装到 ' + result.worldDir + ' · ' + result.id + ' · '
      + (result.bundleHash ?? '').slice(0, 12) + '…', 'ok');
  } catch (error) {
    setStatus('安装失败：' + shortError(error), 'err');
  }
}

window.addEventListener('DOMContentLoaded', () => {
  void init();
});
