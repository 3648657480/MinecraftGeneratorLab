declare function updateCodeEditorView(editorPrefix: string): void;
declare function syncCodeEditorScroll(editorPrefix: string): void;

function wireTerrainEvents(): void {
  const form = byId<HTMLFormElement>('terrain-form');
  const input = (name: string) => form.elements.namedItem(name) as HTMLInputElement;
  const source = byId<HTMLTextAreaElement>('terrain-source');
  const refreshSourceView = () => updateCodeEditorView('terrain');
  const status = byId('terrain-status');
  const installed = byId('terrain-install-result');
  const pathLabel = byId('terrain-source-path');
  const previewButton = byId<HTMLButtonElement>('terrain-preview');
  const buildButton = byId<HTMLButtonElement>('terrain-build');
  const exportButton = byId<HTMLButtonElement>('terrain-export-zip');
  const importButton = byId<HTMLButtonElement>('terrain-import-zip');
  const saveButton = byId<HTMLButtonElement>('terrain-save-document');
  const openButton = byId<HTMLButtonElement>('terrain-open-document');
  const libraryButton = byId<HTMLButtonElement>('terrain-library-button');
  const librarySelect = byId<HTMLSelectElement>('terrain-library-select');
  let libraryPacks: Array<{ id: string; name: string; hash: string; packDir: string }> = [];
  const trust = input('trusted');
  const starter = window.glab.terrainStarter();
  const templates = window.glab.terrainTemplates();
  const templateSelect = byId<HTMLSelectElement>('terrain-template');
  const templateBlock = byId<HTMLInputElement>('terrain-template-block');
  const templateY = byId<HTMLInputElement>('terrain-template-y');
  for (const template of templates) {
    const option = document.createElement('option');
    option.value = template.id;
    option.textContent = template.name;
    templateSelect.appendChild(option);
  }
  templateSelect.value = starter.id;
  for (const key of ['id', 'name', 'entryClass'] as const) input(key).value = starter[key];
  source.value = starter.code;
  queueMicrotask(refreshSourceView);
  source.addEventListener('input', refreshSourceView);
  source.addEventListener('scroll', () => syncCodeEditorScroll('terrain'));
  source.addEventListener('keydown', (event) => {
    if (event.key !== 'Tab') return;
    event.preventDefault();
    const textarea = event.currentTarget as HTMLTextAreaElement;
    textarea.setRangeText('    ', textarea.selectionStart, textarea.selectionEnd, 'end');
    textarea.dispatchEvent(new Event('input', { bubbles: true }));
  });

  const draft = () => ({
    id: input('id').value.trim(), name: input('name').value.trim(),
    entryClass: input('entryClass').value.trim(), code: source.value,
  });
  const view = () => ({
    seed: input('seed').value.trim(),
    chunkX: input('chunkX').valueAsNumber, chunkZ: input('chunkZ').valueAsNumber,
    localZ: input('localZ').valueAsNumber, sliceY: input('sliceY').valueAsNumber,
    bottomY: input('bottomY').valueAsNumber, topY: input('topY').valueAsNumber,
  });
  const switches = Array.from(form.querySelectorAll<HTMLInputElement>('input[name^="switch"]'));
  const requestedSwitches = () => switches.filter((box) => box.checked).map((box) => box.value);
  const refreshSwitches = () => {
    const legacy = input('switchVanillaDecoration').checked;
    input('switchFeatures').disabled = legacy;
    input('switchStructures').disabled = legacy;
  };
  const loadSwitches = (names: string[]) => {
    for (const box of switches) box.checked = names.includes(box.value);
    refreshSwitches();
  };
  loadSwitches([]);
  const refreshPath = () => {
    pathLabel.textContent = input('entryClass').value.trim().replaceAll('.', '/') + '.java';
  };
  refreshPath();
  let busy = false;
  let revision = 0;
  let lastPack: import('../terrain-worker').TerrainBuild | undefined;
  let preview: import('../terrain-preview').TerrainPreview | undefined;
  const refreshButtons = () => {
    previewButton.disabled = busy || !trust.checked;
    buildButton.disabled = busy;
    exportButton.disabled = busy || !lastPack;
  };
  refreshButtons();
  trust.addEventListener('change', refreshButtons);
  form.addEventListener('input', (event) => {
    if (event.target === trust) return;
    revision++;
    if (event.target === source || event.target === input('entryClass')) {
      trust.checked = false;
      refreshButtons();
    }
    if (event.target === input('switchVanillaDecoration')) {
      input('switchFeatures').checked = input('switchStructures').checked = false;
      refreshSwitches();
    }
    if (switches.some((box) => box === event.target) || event.target === source || event.target === input('entryClass')
      || event.target === input('id') || event.target === input('name')) {
      lastPack = undefined;
      refreshButtons();
    }
    refreshPath();
    status.textContent = preview ? '输入已修改。当前画面保留上次采样结果。' : '输入已修改';
  });

  const kinds = ['xy', 'xz', 'top'] as const;
  const render = (data: NonNullable<typeof preview>) => {
    preview = data;
    const { x0, z0, view: sample } = data;
    const { bottomY, topY, localZ, sliceY } = sample;
    byId('terrain-meta').textContent = `Seed ${sample.seed} · Chunk (${sample.chunkX}, ${sample.chunkZ}) · `
      + `Y ${data.minY}…${data.maxYExclusive - 1} · ${data.nonAir.toLocaleString()} / ${data.blocks.toLocaleString()} 非空气`
      + (data.spawn ? ` · Spawn (${data.spawn.x}, ${data.spawn.y}, ${data.spawn.z})` : ' · Spawn none');
    const xRange = `X ${x0}…${x0 + 15}`;
    const zRange = `Z ${z0}…${z0 + 15}`;
    byId('terrain-axis-xy').textContent = `${xRange} · Y ${topY}↓${bottomY} · Z=${z0 + localZ}`;
    byId('terrain-axis-xz').textContent = `${xRange} · ${zRange} · Y=${sliceY}`;
    byId('terrain-axis-top').textContent = `${xRange} · ${zRange}`;
    for (const kind of kinds) {
      const canvas = byId<HTMLCanvasElement>('terrain-' + kind);
      const matrix = data[kind];
      canvas.width = matrix.width;
      canvas.height = matrix.height;
      const scale = Math.max(1, Math.min(8, Math.floor(352 / matrix.height)));
      canvas.style.width = matrix.width * scale + 'px';
      const ctx = canvas.getContext('2d')!;
      matrix.cells.forEach((state, offset) => {
        const color = data.palette[state].color;
        if (color) {
          ctx.fillStyle = color;
          ctx.fillRect(offset % matrix.width, Math.floor(offset / matrix.width), 1, 1);
        }
      });
      if (data.spawn) {
        const spawn = data.spawn;
        let column: number | undefined;
        let row: number | undefined;
        if (kind === 'xy' && spawn.z === z0 + localZ
          && spawn.y >= bottomY && spawn.y <= topY) {
          column = spawn.x - x0;
          row = topY - spawn.y;
        } else if (kind === 'xz' && spawn.y === sliceY
          && spawn.z >= z0 && spawn.z < z0 + 16) {
          column = spawn.x - x0;
          row = spawn.z - z0;
        } else if (kind === 'top' && spawn.x >= x0 && spawn.x < x0 + 16
          && spawn.z >= z0 && spawn.z < z0 + 16) {
          column = spawn.x - x0;
          row = spawn.z - z0;
        }
        if (column !== undefined && row !== undefined
          && column >= 0 && column < 16 && row >= 0 && row < matrix.height) {
          ctx.strokeStyle = '#ff4b3e';
          ctx.lineWidth = 1;
          ctx.strokeRect(column + 0.5, row + 0.5, 1, 1);
        }
      }
      byId('terrain-hover-' + kind).textContent = '悬停查看方块与坐标';
    }
  };

  for (const kind of kinds) {
    const canvas = byId<HTMLCanvasElement>('terrain-' + kind);
    const label = byId('terrain-hover-' + kind);
    canvas.addEventListener('pointermove', (event) => {
      if (!preview) return;
      const bounds = canvas.getBoundingClientRect();
      const x = Math.floor((event.clientX - bounds.left) * canvas.width / bounds.width);
      const row = Math.floor((event.clientY - bounds.top) * canvas.height / bounds.height);
      if (x < 0 || row < 0 || x >= canvas.width || row >= canvas.height) return;
      const offset = row * canvas.width + x;
      const state = preview.palette[preview[kind].cells[offset]].state;
      const y = kind === 'xy' ? preview.view.topY - row
        : kind === 'xz' ? preview.view.sliceY : preview.topYByColumn[offset];
      const z = preview.z0 + (kind === 'xy' ? preview.view.localZ : row);
      label.textContent = `(${preview.x0 + x}, ${y ?? '—'}, ${z}) ${state}`;
    });
    canvas.addEventListener('pointerleave', () => {
      if (preview) label.textContent = '悬停查看方块与坐标';
    });
  }

  const run = async (message: string, operation: () => Promise<void>) => {
    if (busy) return;
    busy = true;
    refreshButtons();
    status.textContent = message;
    try {
      await operation();
    } catch (error) {
      status.textContent = String(error);
    } finally {
      busy = false;
      refreshButtons();
    }
  };
  form.addEventListener('submit', (event) => {
    event.preventDefault();
    if (!trust.checked) return;
    void run('正在编译并采样地形…', async () => {
      const requestedRevision = revision;
      const result = await window.glab.terrainPreview(draft(), view());
      if (revision !== requestedRevision) {
        status.textContent = '输入在采样时已修改，请重新预览。';
        return;
      }
      render(result);
      status.textContent = '地形预览就绪';
    });
  });
  buildButton.addEventListener('click', () => {
    void run('正在选择版本目录…', async () => {
      const result = await window.glab.terrainBuild(draft(), requestedSwitches());
      if (!result) {
        status.textContent = '已取消构建';
        return;
      }
      status.textContent = '地形包构建完成';
      installed.textContent = result.packDir + '\n'
        + (result.switches.length ? `已启用 worldgen 开关: ${result.switches.join(', ')}\n` : 'worldgen 开关: 全部默认关闭\n')
        + 'config/generatorlab.properties\n'
        + `terrain=${result.id}@${result.hash}\n`
        + 'Runtime M2 专用服务器在新世界创建时读取此配置。现有世界不会迁移。';
      installed.classList.remove('hidden');
      lastPack = result;
      refreshButtons();
    });
  });
  exportButton.addEventListener('click', () => {
    const pack = lastPack;
    if (!pack) return;
    void run('正在导出地形包 ZIP…', async () => {
      const result = await window.glab.terrainExportZip(pack.packDir);
      if (!result) {
        status.textContent = '已取消导出';
        return;
      }
      status.textContent = `ZIP 已导出：${result.filePath}（${result.entries} 个文件）`;
    });
  });
  importButton.addEventListener('click', () => {
    void run('正在导入地形包 ZIP…', async () => {
      const result = await window.glab.terrainImportZip();
      if (!result) {
        status.textContent = '已取消导入';
        return;
      }
      const loaded = await window.glab.terrainLoadPackDocument(result.packDir);
      input('id').value = loaded.id;
      input('name').value = loaded.name;
      input('entryClass').value = loaded.entryClass;
      source.value = loaded.code;
      refreshSourceView();
      loadSwitches(result.switches);
      trust.checked = false;
      revision++;
      preview = undefined;
      refreshPath();
      lastPack = result;
      refreshButtons();
      status.textContent = '地形包已导入版本库并回填源码（请重新勾选信任后预览）';
      installed.textContent = result.packDir + '\n'
        + (result.switches.length ? `已启用 worldgen 开关: ${result.switches.join(', ')}\n` : 'worldgen 开关: 全部默认关闭\n')
        + 'config/generatorlab.properties\n'
        + `terrain=${result.id}@${result.hash}\n`
        + 'Runtime M2 专用服务器在新世界创建时读取此配置。现有世界不会迁移。';
      installed.classList.remove('hidden');
    });
  });
  saveButton.addEventListener('click', () => {
    void run('正在保存地形源码文档…', async () => {
      const filePath = await window.glab.terrainSaveDocument(draft());
      status.textContent = filePath ? `源码文档已保存：${filePath}` : '已取消保存';
    });
  });
  openButton.addEventListener('click', () => {
    void run('正在打开地形源码文档…', async () => {
      const result = await window.glab.terrainOpenDocument();
      if (!result) {
        status.textContent = '已取消打开';
        return;
      }
      const opened = result.draft;
      input('id').value = opened.id;
      input('name').value = opened.name;
      input('entryClass').value = opened.entryClass;
      source.value = opened.code;
      refreshSourceView();
      loadSwitches([]);
      trust.checked = false;
      revision++;
      lastPack = undefined;
      preview = undefined;
      refreshPath();
      refreshButtons();
      status.textContent = `已打开源码：${result.filePath}（请重新勾选信任后预览）`;
    });
  });
  const applyTemplate = (template: import('../terrain').TerrainDraft) => {
    if (!template) return;
    input('id').value = template.id;
    input('name').value = template.name;
    input('entryClass').value = template.entryClass;
    source.value = template.code;
    refreshSourceView();
    trust.checked = false;
    revision++;
    lastPack = undefined;
    preview = undefined;
    refreshPath();
    refreshButtons();
    status.textContent = `已载入模板：${template.name}（请重新勾选信任后预览）`;
  };
  const selectedTemplate = () => {
    const template = templates.find((candidate) => candidate.id === templateSelect.value);
    return template?.id === 'param_flat_terrain'
      ? window.glab.terrainParameterizedFlat(templateBlock.value, templateY.value) : template;
  };
  templateSelect.addEventListener('change', () => {
    const template = selectedTemplate();
    if (template) applyTemplate(template);
  });
  for (const field of [templateBlock, templateY]) {
    field.addEventListener('input', () => {
      if (templateSelect.value !== 'param_flat_terrain') return;
      const template = selectedTemplate();
      if (template) applyTemplate(template);
    });
  }
  const showLibraryPack = async (index: number) => {
    const pack = libraryPacks[index];
    if (!pack) return;
    const opened = await window.glab.terrainLibraryOpen(pack.packDir);
    input('id').value = opened.id;
    input('name').value = opened.name;
    input('entryClass').value = opened.entryClass;
    source.value = opened.code;
    refreshSourceView();
    trust.checked = false;
    revision++;
    preview = undefined;
    lastPack = undefined;
    refreshPath();
    refreshButtons();
    status.textContent = `已从版本库打开：${pack.name} @ ${pack.hash.slice(0, 8)}（请重新勾选信任后预览）`;
  };
  libraryButton.addEventListener('click', () => {
    void run('正在选择版本目录并列出地形库…', async () => {
      const listed = await window.glab.terrainLibraryList();
      if (!listed) {
        status.textContent = '已取消打开版本库';
        return;
      }
      libraryPacks = listed.packs;
      librarySelect.innerHTML = '';
      libraryPacks.forEach((pack, index) => {
        const option = document.createElement('option');
        option.value = String(index);
        option.textContent = `${pack.name} · ${pack.id}@${pack.hash.slice(0, 8)}`;
        librarySelect.appendChild(option);
      });
      if (!libraryPacks.length) {
        librarySelect.classList.add('hidden');
        status.textContent = '该版本库中没有地形包';
        return;
      }
      librarySelect.classList.remove('hidden');
      librarySelect.value = '0';
      await showLibraryPack(0);
    });
  });
  librarySelect.addEventListener('change', () => {
    const index = Number(librarySelect.value);
    void run('正在打开版本库地形包…', async () => {
      await showLibraryPack(index);
    });
  });
}
