import { useMemo, useState } from 'react';
import { Check, Copy, Download, FileCode2, Folder } from 'lucide-react';
import JSZip from 'jszip';
import { appConfig } from '../config/appConfig';
import type { TranslationBundle } from '../i18n/translations';

const androidRawFiles = import.meta.glob('/android-app/**/*', {
  query: '?raw',
  import: 'default',
  eager: true,
}) as Record<string, string>;

interface AndroidSourceExplorerProps {
  t: TranslationBundle;
}

export function AndroidSourceExplorer({ t }: AndroidSourceExplorerProps) {
  const filePaths = useMemo(() => {
    return Object.keys(androidRawFiles).sort((a, b) => a.localeCompare(b));
  }, []);

  const defaultFile =
    filePaths.find((p) => p.endsWith('LedgerRepository.java')) ??
    filePaths.find((p) => p.endsWith('app/build.gradle')) ??
    filePaths[0] ??
    '';

  const [selectedPath, setSelectedPath] = useState<string>(defaultFile);
  const [copied, setCopied] = useState(false);
  const [downloading, setDownloading] = useState(false);

  const selectedContent = selectedPath ? androidRawFiles[selectedPath] ?? '' : '';

  const handleCopy = async () => {
    if (!selectedContent) return;
    await navigator.clipboard.writeText(selectedContent);
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  const handleDownloadZip = async () => {
    setDownloading(true);
    try {
      const zip = new JSZip();
      for (const [fullPath, content] of Object.entries(androidRawFiles)) {
        const cleanPath = fullPath.replace(/^\/android-app\//, 'ClearLedger-Android-Java17/');
        zip.file(cleanPath, content);
      }
      const blob = await zip.generateAsync({ type: 'blob' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = appConfig.androidZipFilename;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
    } finally {
      setDownloading(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-4 pb-6 border-b border-slate-200">
        <div>
          <h2 className="text-xl font-semibold text-slate-900">{t.androidProjectTitle}</h2>
          <p className="text-sm text-slate-600 mt-1 max-w-3xl">{t.androidProjectSubtitle}</p>
          <div className="flex flex-wrap items-center gap-2 text-xs text-slate-500 mt-2">
            <span>Java 17 Toolchain</span>
            <span aria-hidden="true">·</span>
            <span>Gradle 8.6 (AGP 8.3.2)</span>
            <span aria-hidden="true">·</span>
            <span>Room SQLite 2.6.1</span>
            <span aria-hidden="true">·</span>
            <span>{filePaths.length} project files</span>
          </div>
        </div>

        <button
          type="button"
          onClick={handleDownloadZip}
          disabled={downloading}
          className="inline-flex items-center justify-center gap-2 py-2.5 px-5 rounded-lg bg-[#0F4C5C] text-white text-sm font-medium hover:bg-[#0B3945] transition-colors whitespace-nowrap shrink-0 disabled:opacity-60"
        >
          <Download className="w-4 h-4" />
          <span>{t.downloadZip}</span>
        </button>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 border border-slate-200 rounded-xl bg-white overflow-hidden">
        <aside className="lg:col-span-4 border-b lg:border-b-0 lg:border-r border-slate-200 bg-slate-50/70 max-h-[600px] overflow-y-auto p-3">
          <div className="flex items-center gap-2 px-2 py-1.5 text-xs font-medium text-slate-500 mb-1">
            <Folder className="w-3.5 h-3.5" />
            <span>ClearLedger-Android-Java17</span>
          </div>
          <div className="space-y-0.5">
            {filePaths.map((path) => {
              const display = path.replace(/^\/android-app\//, '');
              const active = path === selectedPath;
              return (
                <button
                  key={path}
                  type="button"
                  onClick={() => setSelectedPath(path)}
                  className={`w-full text-left px-2.5 py-2 rounded-md text-xs flex items-center gap-2 transition-colors ${
                    active
                      ? 'bg-[#0F4C5C] text-white font-medium'
                      : 'text-slate-700 hover:bg-slate-200/70'
                  }`}
                >
                  <FileCode2 className="w-3.5 h-3.5 shrink-0 opacity-80" />
                  <span className="truncate font-mono">{display}</span>
                </button>
              );
            })}
          </div>
        </aside>

        <div className="lg:col-span-8 flex flex-col max-h-[600px]">
          <div className="flex items-center justify-between px-4 py-2.5 border-b border-slate-200 bg-white">
            <span className="text-xs font-mono text-slate-600 truncate">
              {selectedPath ? selectedPath.replace(/^\/android-app\//, '') : t.noFileSelected}
            </span>
            <button
              type="button"
              onClick={handleCopy}
              className="inline-flex items-center gap-1.5 py-1.5 px-3 rounded-md border border-slate-200 text-xs font-medium text-slate-700 hover:bg-slate-50 transition-colors whitespace-nowrap shrink-0"
            >
              {copied ? <Check className="w-3.5 h-3.5 text-emerald-600" /> : <Copy className="w-3.5 h-3.5" />}
              <span>{copied ? t.copied : t.copyFile}</span>
            </button>
          </div>
          <pre className="p-4 text-xs font-mono text-slate-800 bg-slate-50/40 overflow-auto flex-1 leading-relaxed">
            <code>{selectedContent}</code>
          </pre>
        </div>
      </div>
    </div>
  );
}
