export const RESUME_IMPORT_HINT = 'PDF up to 1 MB · TXT up to 100,000 characters · LaTeX up to 200,000 characters';
export const LATEX_IMPORT_CONTENT = 'Original LaTeX import';

export function resumeImportType(file: File) {
  const extension = file.name.split('.').at(-1)?.toLowerCase();
  if (!file.name.includes('.') || (extension !== 'pdf' && extension !== 'txt' && extension !== 'tex')) {
    throw new Error('Choose a text-based PDF, UTF-8 TXT or single-file LaTeX resume.');
  }
  if (!file.size || file.size > 1_000_000) {
    throw new Error('Choose a non-empty resume file up to 1 MB.');
  }
  return extension;
}

export async function readResumeImport(file: File, type: 'txt' | 'tex') {
  const limit = type === 'tex' ? 200_000 : 100_000;
  let text: string;
  try {
    text = new TextDecoder('utf-8', { fatal: true }).decode(await file.arrayBuffer());
  } catch {
    throw new Error('Save the resume as a UTF-8 file and try again.');
  }
  if (!text.trim() || text.includes('\u0000') || text.length > limit) {
    throw new Error(`The file must contain readable text, up to ${limit.toLocaleString('en-US')} characters.`);
  }
  return text;
}
