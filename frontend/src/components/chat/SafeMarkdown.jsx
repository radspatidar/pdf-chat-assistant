import React from 'react';

/**
 * XSS-Safe Markdown & Plain Text Renderer
 *
 * Renders LLM output safely using standard React elements without
 * any dangerouslySetInnerHTML or arbitrary HTML execution.
 *
 * Supports:
 * - Code blocks (```lang ... ```)
 * - Inline code (`code`)
 * - Bold (**bold**) and Italic (*italic*)
 * - Unordered lists (- or *)
 * - Numbered lists (1. 2.)
 * - Line breaks and paragraphs
 * - Source references like [Doc 1, Page 2]
 */
export function SafeMarkdown({ content = '' }) {
  if (!content) return null;

  // Split content into code blocks and normal text blocks
  const blocks = splitCodeBlocks(content);

  return (
    <div style={styles.container}>
      {blocks.map((block, index) => {
        if (block.type === 'code') {
          return (
            <div key={`code-block-${index}`} style={styles.codeBlockWrapper}>
              {block.language && (
                <div style={styles.codeHeader}>
                  <span style={styles.codeLanguage}>{block.language}</span>
                </div>
              )}
              <pre style={styles.pre}>
                <code style={styles.codeBlock}>{block.code}</code>
              </pre>
            </div>
          );
        }

        return (
          <React.Fragment key={`text-block-${index}`}>
            {renderTextParagraphs(block.text)}
          </React.Fragment>
        );
      })}
    </div>
  );
}

/**
 * Split text by fenced code blocks (```lang ... ```)
 */
function splitCodeBlocks(text) {
  const blocks = [];
  const codeBlockRegex = /```([a-zA-Z0-9_-]*)\n?([\s\S]*?)```/g;
  let lastIndex = 0;
  let match;

  while ((match = codeBlockRegex.exec(text)) !== null) {
    if (match.index > lastIndex) {
      blocks.push({
        type: 'text',
        text: text.slice(lastIndex, match.index),
      });
    }

    blocks.push({
      type: 'code',
      language: match[1]?.trim() || '',
      code: match[2]?.trimEnd() || '',
    });

    lastIndex = match.index + match[0].length;
  }

  if (lastIndex < text.length) {
    blocks.push({
      type: 'text',
      text: text.slice(lastIndex),
    });
  }

  return blocks;
}

/**
 * Render paragraphs, lists, and line breaks from text
 */
function renderTextParagraphs(text) {
  const paragraphs = text.split(/\n{2,}/);

  return paragraphs.map((para, pIdx) => {
    const trimmed = para.trim();
    if (!trimmed) return null;

    const lines = trimmed.split('\n');

    // Check if this paragraph is a bulleted list
    const isBulletList = lines.every((line) => /^[-*]\s+/.test(line.trim()));
    if (isBulletList) {
      return (
        <ul key={`ul-${pIdx}`} style={styles.list}>
          {lines.map((line, lIdx) => (
            <li key={`li-${lIdx}`} style={styles.listItem}>
              {renderInlineFormatting(line.replace(/^[-*]\s+/, ''))}
            </li>
          ))}
        </ul>
      );
    }

    // Check if this paragraph is a numbered list
    const isNumberedList = lines.every((line) => /^\d+\.\s+/.test(line.trim()));
    if (isNumberedList) {
      return (
        <ol key={`ol-${pIdx}`} style={styles.list}>
          {lines.map((line, lIdx) => (
            <li key={`li-${lIdx}`} style={styles.listItem}>
              {renderInlineFormatting(line.replace(/^\d+\.\s+/, ''))}
            </li>
          ))}
        </ol>
      );
    }

    // Standard paragraph with inline breaks
    return (
      <p key={`p-${pIdx}`} style={styles.paragraph}>
        {lines.map((line, lIdx) => (
          <React.Fragment key={`line-${lIdx}`}>
            {lIdx > 0 && <br />}
            {renderInlineFormatting(line)}
          </React.Fragment>
        ))}
      </p>
    );
  });
}

/**
 * Parses bold, italic, inline code, and citation references safely
 */
function renderInlineFormatting(text) {
  if (!text) return null;

  // Split by inline code first: `code`
  const codeParts = text.split(/(`[^`]+`)/g);

  return codeParts.map((part, index) => {
    if (part.startsWith('`') && part.endsWith('`') && part.length >= 2) {
      return (
        <code key={`code-${index}`} style={styles.inlineCode}>
          {part.slice(1, -1)}
        </code>
      );
    }

    // Parse bold and italics within non-code text
    return (
      <span key={`text-${index}`}>
        {renderBoldAndItalics(part)}
      </span>
    );
  });
}

/**
 * Parse **bold** and *italic*
 */
function renderBoldAndItalics(text) {
  // Regex to tokenize **bold** or *italic* or [Doc X, Page Y]
  const regex = /(\*\*[^*]+\*\*|\*[^*]+\*|\[(?:Doc|Document)\s*\d+[^\]]*\])/g;
  const parts = text.split(regex);

  return parts.map((part, index) => {
    if (part.startsWith('**') && part.endsWith('**') && part.length >= 4) {
      return (
        <strong key={`b-${index}`} style={styles.bold}>
          {part.slice(2, -2)}
        </strong>
      );
    }
    if (part.startsWith('*') && part.endsWith('*') && part.length >= 2) {
      return (
        <em key={`i-${index}`} style={styles.italic}>
          {part.slice(1, -1)}
        </em>
      );
    }
    if (/^\[(?:Doc|Document)\s*\d+[^\]]*\]$/i.test(part)) {
      return (
        <span key={`cite-${index}`} style={styles.citationBadge}>
          {part}
        </span>
      );
    }
    return part;
  });
}

const styles = {
  container: {
    display: 'flex',
    flexDirection: 'column',
    gap: '10px',
    lineHeight: 1.6,
    wordBreak: 'break-word',
  },
  paragraph: {
    margin: 0,
    fontSize: 'var(--font-size-sm)',
    color: 'inherit',
  },
  list: {
    margin: '4px 0 6px 20px',
    padding: 0,
    display: 'flex',
    flexDirection: 'column',
    gap: '4px',
  },
  listItem: {
    fontSize: 'var(--font-size-sm)',
    lineHeight: 1.5,
  },
  inlineCode: {
    fontFamily: 'var(--font-mono)',
    fontSize: '0.85em',
    padding: '2px 5px',
    backgroundColor: 'var(--color-bg-subtle)',
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-sm)',
    color: 'var(--color-primary)',
  },
  codeBlockWrapper: {
    margin: '6px 0',
    backgroundColor: '#0f172a',
    borderRadius: 'var(--radius-md)',
    overflow: 'hidden',
    border: '1px solid #1e293b',
  },
  codeHeader: {
    padding: '4px 12px',
    backgroundColor: '#1e293b',
    borderBottom: '1px solid #334155',
    display: 'flex',
    justifyContent: 'flex-end',
  },
  codeLanguage: {
    fontSize: '11px',
    fontWeight: 600,
    color: '#94a3b8',
    textTransform: 'uppercase',
    letterSpacing: '0.05em',
  },
  pre: {
    margin: 0,
    padding: '12px 16px',
    overflowX: 'auto',
  },
  codeBlock: {
    fontFamily: 'var(--font-mono)',
    fontSize: '12px',
    color: '#e2e8f0',
    lineHeight: 1.5,
  },
  bold: {
    fontWeight: 600,
  },
  italic: {
    fontStyle: 'italic',
  },
  citationBadge: {
    display: 'inline-block',
    fontSize: '11px',
    fontWeight: 600,
    fontFamily: 'var(--font-mono)',
    padding: '1px 6px',
    borderRadius: 'var(--radius-sm)',
    backgroundColor: 'var(--color-primary-subtle)',
    color: 'var(--color-primary)',
    border: '1px solid var(--color-primary-border)',
    margin: '0 2px',
  },
};
