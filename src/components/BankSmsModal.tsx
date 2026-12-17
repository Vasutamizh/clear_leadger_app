import { useState, type FormEvent } from 'react';
import { BellRing, MessageSquareText, X } from 'lucide-react';
import type { TranslationBundle } from '../i18n/translations';
import type { Account, CurrencyCode, ParsedBankMessage } from '../types/ledger';
import { INDIAN_BANK_SMS_SAMPLES, parseIndianBankSms } from '../utils/bankSmsParser';
import { InfoTip } from './InfoTip';

interface BankSmsModalProps {
  accounts: Account[];
  currency: CurrencyCode;
  t: TranslationBundle;
  onClose: () => void;
  onNotifyParsed: (parsed: ParsedBankMessage) => void;
}

export function BankSmsModal({
  accounts,
  currency,
  t,
  onClose,
  onNotifyParsed,
}: BankSmsModalProps) {
  const [sender, setSender] = useState(INDIAN_BANK_SMS_SAMPLES[0].sender);
  const [messageBody, setMessageBody] = useState(INDIAN_BANK_SMS_SAMPLES[0].body);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const handleDetect = (e: FormEvent) => {
    e.preventDefault();
    const parsed = parseIndianBankSms(sender, messageBody, accounts, currency);
    if (!parsed) {
      setErrorMsg(t.smsParseError);
      return;
    }
    setErrorMsg(null);
    onNotifyParsed(parsed);
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 backdrop-blur-xs p-4"
      role="dialog"
      aria-modal="true"
    >
      <div className="w-full max-w-xl rounded-xl bg-white border border-slate-200 shadow-lg overflow-hidden">
        <div className="flex items-center justify-between px-6 py-4 border-b border-slate-200">
          <div className="flex items-center gap-2">
            <MessageSquareText className="w-4 h-4 text-[#0F4C5C]" />
            <h2 className="text-base font-semibold text-slate-900">{t.bankSmsTitle}</h2>
            <InfoTip text={t.infoBankSms} />
          </div>
          <button
            type="button"
            onClick={onClose}
            className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg text-slate-500 hover:text-slate-900 hover:bg-slate-100 transition-colors"
            aria-label={t.cancel}
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <form onSubmit={handleDetect} className="p-6 space-y-4">
          <p className="text-xs text-slate-600 leading-relaxed">{t.bankSmsSubtitle}</p>

          <div>
            <p className="text-xs font-medium text-slate-600 mb-2">{t.sampleMessagesLabel}</p>
            <div className="flex flex-wrap gap-2">
              {INDIAN_BANK_SMS_SAMPLES.map((sample) => (
                <button
                  key={sample.id}
                  type="button"
                  onClick={() => {
                    setSender(sample.sender);
                    setMessageBody(sample.body);
                    setErrorMsg(null);
                  }}
                  className="px-3 py-1.5 rounded-lg border border-slate-200 bg-slate-50 hover:bg-[#E6F0F2] hover:border-[#0F4C5C]/30 text-xs font-medium text-slate-700 hover:text-[#0F4C5C] transition-colors whitespace-nowrap"
                >
                  {sample.label}
                </button>
              ))}
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-600 mb-1.5">
              {t.smsSenderLabel}
            </label>
            <input
              type="text"
              value={sender}
              onChange={(e) => setSender(e.target.value)}
              placeholder="AD-HDFCBK / VK-CUBANK"
              className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
            />
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-600 mb-1.5">
              {t.smsMessageLabel}
            </label>
            <textarea
              rows={3}
              required
              value={messageBody}
              onChange={(e) => setMessageBody(e.target.value)}
              className="w-full p-3 rounded-lg border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
            />
          </div>

          {errorMsg && <p className="text-xs text-red-600 font-medium">{errorMsg}</p>}

          <div className="flex items-center justify-end gap-3 pt-2 border-t border-slate-100">
            <button
              type="button"
              onClick={onClose}
              className="py-2 px-4 text-sm font-medium text-slate-600 hover:text-slate-900 rounded-lg hover:bg-slate-100 transition-colors"
            >
              {t.cancel}
            </button>
            <button
              type="submit"
              className="inline-flex items-center gap-2 py-2 px-4 text-sm font-medium text-white bg-[#0F4C5C] hover:bg-[#0B3945] rounded-lg transition-colors whitespace-nowrap"
            >
              <BellRing className="w-4 h-4" />
              <span>{t.detectNotify}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
