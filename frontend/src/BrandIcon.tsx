const paths: Record<string, string> = {
  Download: 'M12 3v12M7 10l5 5 5-5M4 17v4h16v-4',
  Delete: 'M3 6h18M9 6V3h6v3M6 6l1 15h10l1-15M10 10v7M14 10v7',
  Feedback: 'M4 4h16v12H9l-5 4V4M8 8h8M8 12h5',
  Filters: 'M4 6h16M4 12h16M4 18h16M8 3v6M16 9v6M10 15v6',
  ChevronDown: 'M6 9l6 6 6-6',
  ChevronUp: 'M6 15l6-6 6 6',
  Add: 'M12 5v14M5 12h14',
  Lock: 'M6 10h12v11H6zM8 10V7a4 4 0 0 1 8 0v3',
  List: 'M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01',
  Board: 'M3 4h18v16H3zM9 4v16M15 4v16',
  Menu: 'M4 6h16M4 12h16M4 18h16',
  Check: 'M5 12l4 4L19 6',
  Pathwise: 'M4 20L20 4M7 4h13v13',
  Remote: 'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0 M3 12h18 M12 3a18 18 0 0 1 0 18 18 18 0 0 1 0-18',
  Overview: "M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z",
  "Discover jobs": "M21 21l-5-5 M18 10a8 8 0 1 1-16 0 8 8 0 0 1 16 0",
  "Saved jobs": "M6 3h12v18l-6-4-6 4z",
  Applications: "M3 7h18v14H3z M8 7V3h8v4 M3 12h18 M10 12v3h4v-3",
  Resumes: "M5 2h9l5 5v15H5z M14 2v6h5 M8 12h8 M8 16h8",
  "Cover letters": "M3 5h18v14H3z M3 5l9 8 9-8",
  "Interview prep": "M3 3h18v14H9l-6 4z M7 8h10 M7 12h6",
  "Saved searches": "M4 4h16v4l-6 6v6l-4-2v-4L4 8z",
  Profile:
    "M16 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0 M4 21v-3a6 6 0 0 1 6-6h4a6 6 0 0 1 6 6v3",
  Settings: "M4 6h16 M4 12h16 M4 18h16 M8 3v6 M16 9v6 M10 15v6",
};
export default function BrandIcon({ name }: { name: string }) {
  return (
    <svg
      width="20"
      height="20"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.6"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d={paths[name] || paths.Resumes} />
    </svg>
  );
}
