import { contextBridge, ipcRenderer } from 'electron';

contextBridge.exposeInMainWorld('glab', {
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
  managerAdd: (project: unknown, versionDir: string) =>
    ipcRenderer.invoke('glab:manager-add', project, versionDir),
  managerDelete: (versionDir: string, id: string, bundleHash: string) =>
    ipcRenderer.invoke('glab:manager-delete', versionDir, id, bundleHash),
});
