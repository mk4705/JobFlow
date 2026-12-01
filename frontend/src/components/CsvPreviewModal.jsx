import { useEffect, useMemo, useState } from 'react';
import { Download, FileSpreadsheet, X } from 'lucide-react';
import { downloadArtifactCsv, previewArtifact } from '../services/jobFlowService';
import { extractErrorMessage } from '../services/apiClient';
import { formatBytes, formatDateTime, parseCsvRows } from '../utils/formatters';
import { LoadingSpinner } from './LoadingSpinner';
import { ErrorAlert } from './ErrorAlert';

export function CsvPreviewModal({ artifactId, onClose }) {
  const [preview, setPreview] = useState(null);
  const [loading, setLoading] = useState(true);
  const [downloading, setDownloading] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!artifactId) return undefined;
    let active = true;
    setLoading(true);
    setError('');
    previewArtifact(artifactId)
      .then((data) => {
        if (active) setPreview(data);
      })
      .catch((err) => {
        if (active) setError(extractErrorMessage(err, 'Failed to load CSV report preview.'));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [artifactId]);

  const parsedSections = useMemo(() => {
    if (!preview?.csvContent) return { primaryHeader: [], primaryRows: [], summaryRows: [] };
    const allRows = parseCsvRows(preview.csvContent);
    const blankIdx = allRows.findIndex((r) => r.length === 1 && r[0] === '');
    const mainPart = blankIdx >= 0 ? allRows.slice(0, blankIdx) : allRows;
    const summaryPart = blankIdx >= 0 ? allRows.slice(blankIdx + 1) : [];
    return {
      primaryHeader: mainPart[0] || [],
      primaryRows: mainPart.slice(1),
      summaryRows: summaryPart,
    };
  }, [preview]);

  if (!artifactId) return null;

  const handleDownload = async () => {
    setDownloading(true);
    setError('');
    try {
      await downloadArtifactCsv(artifactId, preview?.fileName || `report-${artifactId}.csv`);
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to download CSV file.'));
    } finally {
      setDownloading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/60 p-4 backdrop-blur-sm">
      <div className="flex max-h-[90vh] w-full max-w-5xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-2xl">
        <div className="flex items-center justify-between border-b border-slate-200 bg-slate-50 px-6 py-4">
          <div className="flex items-center gap-3">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-violet-100 text-violet-700">
              <FileSpreadsheet className="h-5 w-5" />
            </div>
            <div>
              <h3 className="text-base font-semibold text-slate-900">
                {preview?.fileName || `Report Artifact #${artifactId}`}
              </h3>
              {preview && (
                <p className="text-xs text-slate-500">
                  {formatBytes(preview.fileSizeBytes)} • Generated {formatDateTime(preview.createdAt)}
                </p>
              )}
            </div>
          </div>

          <div className="flex items-center gap-2">
            {preview && (
              <button
                type="button"
                disabled={downloading}
                onClick={handleDownload}
                className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white shadow-sm hover:bg-blue-700 disabled:opacity-50"
              >
                <Download className="h-4 w-4" />
                {downloading ? 'Downloading...' : 'Download CSV'}
              </button>
            )}
            <button
              type="button"
              onClick={onClose}
              className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-200 hover:text-slate-700"
              aria-label="Close preview"
            >
              <X className="h-5 w-5" />
            </button>
          </div>
        </div>

        <div className="flex-1 space-y-4 overflow-y-auto p-6">
          <ErrorAlert message={error} onDismiss={() => setError('')} />

          {loading ? (
            <LoadingSpinner label="Loading CSV report..." />
          ) : (
            preview && (
              <>
                {preview.summary && Object.keys(preview.summary).length > 0 && (
                  <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                    <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                      <p className="text-[11px] font-semibold uppercase text-slate-500">Report Type</p>
                      <p className="mt-1 text-sm font-semibold text-slate-900">
                        {preview.summary.reportType || '—'}
                      </p>
                    </div>
                    <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                      <p className="text-[11px] font-semibold uppercase text-slate-500">Total Shipments</p>
                      <p className="mt-1 text-sm font-semibold text-slate-900">
                        {preview.summary.totalShipments ?? '—'}
                      </p>
                    </div>
                    <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                      <p className="text-[11px] font-semibold uppercase text-slate-500">Total Weight (kg)</p>
                      <p className="mt-1 text-sm font-semibold text-slate-900">
                        {preview.summary.totalWeightKg ?? '—'}
                      </p>
                    </div>
                    <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
                      <p className="text-[11px] font-semibold uppercase text-slate-500">Date Filter</p>
                      <p className="mt-1 text-sm font-semibold text-slate-900">
                        {preview.summary.startDate || 'ALL'} → {preview.summary.endDate || 'ALL'}
                      </p>
                    </div>
                  </div>
                )}

                {parsedSections.primaryHeader.length > 0 && (
                  <div className="overflow-x-auto rounded-lg border border-slate-200">
                    <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
                      <thead className="bg-slate-100">
                        <tr>
                          {parsedSections.primaryHeader.map((col, idx) => (
                            <th key={idx} className="whitespace-nowrap px-3 py-2.5 font-semibold text-slate-700">
                              {col}
                            </th>
                          ))}
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-100 bg-white">
                        {parsedSections.primaryRows.map((row, rIdx) => (
                          <tr key={rIdx} className="hover:bg-slate-50">
                            {row.map((cell, cIdx) => (
                              <td key={cIdx} className="whitespace-nowrap px-3 py-2 text-slate-700">
                                {cell}
                              </td>
                            ))}
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}

                {parsedSections.summaryRows.length > 1 && (
                  <div className="overflow-x-auto rounded-lg border border-slate-200">
                    <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
                      <thead className="bg-slate-50">
                        <tr>
                          {parsedSections.summaryRows[0].map((col, idx) => (
                            <th key={idx} className="px-3 py-2 font-semibold text-slate-700">
                              {col}
                            </th>
                          ))}
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-100 bg-white">
                        {parsedSections.summaryRows.slice(1).map((row, idx) => (
                          <tr key={idx}>
                            {row.map((cell, cIdx) => (
                              <td key={cIdx} className="px-3 py-2 text-slate-700">
                                {cell}
                              </td>
                            ))}
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </>
            )
          )}
        </div>
      </div>
    </div>
  );
}
