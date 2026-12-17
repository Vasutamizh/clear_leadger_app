import { useEffect, useRef, useState } from 'react';
import { Info } from 'lucide-react';

interface InfoTipProps {
  text: string;
  label?: string;
}

export function InfoTip({ text, label = 'More information' }: InfoTipProps) {
  const [open, setOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const handleOutside = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    const handleKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false);
    };
    document.addEventListener('mousedown', handleOutside);
    document.addEventListener('keydown', handleKey);
    return () => {
      document.removeEventListener('mousedown', handleOutside);
      document.removeEventListener('keydown', handleKey);
    };
  }, [open]);

  return (
    <div ref={containerRef} className="relative inline-flex items-center">
      <button
        type="button"
        onClick={(e) => {
          e.stopPropagation();
          setOpen((v) => !v);
        }}
        aria-label={label}
        aria-expanded={open}
        title={text}
        className="w-6 h-6 rounded-full inline-flex items-center justify-center text-slate-400 hover:text-[#0F4C5C] hover:bg-[#E6F0F2] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#0F4C5C] transition-colors"
      >
        <Info className="w-3.5 h-3.5" />
      </button>

      {open && (
        <div
          role="tooltip"
          className="absolute left-0 top-full mt-1.5 z-40 w-64 rounded-lg bg-white border border-slate-200 shadow-lg p-3 text-xs leading-relaxed text-slate-600 font-normal"
        >
          {text}
        </div>
      )}
    </div>
  );
}
