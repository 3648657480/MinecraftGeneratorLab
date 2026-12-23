import { contextBridge, ipcRenderer } from 'electron';
import { defaultWorldProfile } from './world';
import { terrainParameterizedFlat, terrainStarter, terrainTemplates } from './terrain';

contextBridge.exposeInMainWorld('glab', {
  defaultWorldProfile,
  terrainStarter,
  terrainTemplates,
  terrainParameterizedFlat,
  terrainPreview: (draft: unknown, view: unknown) => ipcRenderer.invoke('glab:terrain-preview', draft, view),
  terrainBuild: (draft: unknown, switches?: string[]) => ipcRenderer.invoke('glab:terrain-build', draft, switches),
  terrainExportZip: (packDir: string) => ipcRenderer.invoke('glab:terrain-export-zip', packDir),
  terrainImportZip: () => ipcRenderer.invoke('glab:terrain-import-zip'),
  terrainLoadPackDocument: (packDir: string) => ipcRenderer.invoke('glab:terrain-load-pack-document', packDir),
  terrainLibraryList: () => ipcRenderer.invoke('glab:terrain-library-list'),
  terrainLibraryOpen: (packDir: string) => ipcRenderer.invoke('glab:terrain-library-open', packDir),
  terrainSaveDocument: (draft: unknown) => ipcRenderer.invoke('glab:terrain-save-document', draft),
  terrainOpenDocument: () => ipcRenderer.invoke('glab:terrain-open-document'),
  worldExport: (profile: unknown) => ipcRenderer.invoke('glab:world-export', profile),
  worldInstall: (profile: unknown) => ipcRenderer.invoke('glab:world-install', profile),
  info: () => ipcRenderer.invoke('glab:info'),
  templates: () => ipcRenderer.invoke('glab:templates'),
  presets: () => ipcRenderer.invoke('glab:presets'),
  preview: (instance: unknown, view: unknown) => ipcRenderer.invoke('glab:preview', instance, view),
  saveInstance: (instance: unknown, filePath: string | null) =>
    ipcRenderer.invoke('glab:save-instance', instance, filePath),
  openInstance: () => ipcRenderer.invoke('glab:open-instance'),
  saveInstances: (instances: unknown[]) => ipcRenderer.invoke('glab:save-instances', instances),
  compile: (instance: unknown) => ipcRenderer.invoke('glab:compile', instance),
  materialize: (input: unknown) => ipcRenderer.invoke('glab:materialize', input),
  example: (which: string) => ipcRenderer.invoke('glab:example', which),
  exportMod: (project: unknown) => ipcRenderer.invoke('glab:export-mod', project),
  installGenerator: (instance: unknown) => ipcRenderer.invoke('glab:install-generator', instance),
  managerOpen: () => ipcRenderer.invoke('glab:manager-open'),
  managerAdd: (project: unknown, token: string) =>
    ipcRenderer.invoke('glab:manager-add', project, token),
  managerDelete: (token: string, id: string, bundleHash: string) =>
    ipcRenderer.invoke('glab:manager-delete', token, id, bundleHash),
});
