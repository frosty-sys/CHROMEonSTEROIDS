/* Semantic & ARIA-first site driver selector configs for Web-to-API AI routing.
 * Shared between background.js and content/site-driver.js. Zero API keys.
 */
(function (root) {
  const SITE_DRIVERS = {
    chatgpt: {
      id: "chatgpt",
      name: "ChatGPT",
      prefix: "/gpt",
      url: "https://chatgpt.com/",
      matchHosts: ["chatgpt.com", "chat.openai.com"],
      inputSelectors: [
        '#prompt-textarea',
        'div[contenteditable="true"][id="prompt-textarea"]',
        'div[contenteditable="true"][role="textbox"]',
        'textarea[placeholder*="Message" i]',
        'textarea'
      ],
      sendSelectors: [
        'button[data-testid="send-button"]',
        'button[aria-label*="Send prompt" i]',
        'button[aria-label*="Send message" i]',
        'form button[type="submit"]'
      ],
      stopSelectors: [
        'button[data-testid="stop-button"]',
        'button[aria-label*="Stop generating" i]',
        'button[aria-label*="Stop streaming" i]'
      ],
      responseSelectors: [
        '[data-message-author-role="assistant"] .markdown',
        '[data-message-author-role="assistant"]',
        'article[data-testid^="conversation-turn-"]:last-of-type .markdown'
      ],
      doneIndicators: [
        'button[data-testid="copy-turn-action-button"]',
        'button[aria-label*="Copy" i]',
        'button[aria-label*="Regenerate" i]'
      ],
      authMarkers: [
        'button[data-testid="login-button"]',
        'a[href*="/auth/login"]',
        'button[data-testid="welcome-login-button"]'
      ]
    },
    gemini: {
      id: "gemini",
      name: "Gemini",
      prefix: "/gem",
      url: "https://gemini.google.com/app",
      matchHosts: ["gemini.google.com"],
      inputSelectors: [
        'div.ql-editor[contenteditable="true"]',
        'rich-textarea div[contenteditable="true"]',
        'div[contenteditable="true"][role="textbox"]',
        'textarea[aria-label*="prompt" i]'
      ],
      sendSelectors: [
        'button[aria-label*="Send message" i]',
        'button.send-button',
        'button[mattooltip*="Send" i]',
        'button[aria-label*="Submit" i]'
      ],
      stopSelectors: [
        'button[aria-label*="Stop response" i]',
        'button[aria-label*="Stop generating" i]',
        'button[aria-label*="Stop" i].stop'
      ],
      responseSelectors: [
        'message-content .markdown',
        'model-response message-content',
        '.model-response-text'
      ],
      doneIndicators: [
        'button[aria-label*="Copy response" i]',
        'button[aria-label*="Good response" i]',
        'button[aria-label*="Copy" i]'
      ],
      authMarkers: [
        'a[href*="accounts.google.com/ServiceLogin"]',
        'button[aria-label*="Sign in" i]'
      ]
    },
    claude: {
      id: "claude",
      name: "Claude",
      prefix: "/claude",
      url: "https://claude.ai/new",
      matchHosts: ["claude.ai"],
      inputSelectors: [
        'div.ProseMirror[contenteditable="true"]',
        'fieldset div[contenteditable="true"]',
        'div[contenteditable="true"][role="textbox"]',
        'textarea'
      ],
      sendSelectors: [
        'button[aria-label="Send message"]',
        'button[aria-label*="Send" i]',
        'fieldset button[type="button"]:last-of-type'
      ],
      stopSelectors: [
        'button[aria-label*="Stop response" i]',
        'button[aria-label*="Stop" i]'
      ],
      responseSelectors: [
        'div[data-is-streaming] .font-claude-message',
        '.font-claude-response',
        '.font-claude-message',
        'div[data-test-render-count] .grid-cols-1'
      ],
      doneIndicators: [
        'button[aria-label*="Copy" i]',
        'button[aria-label*="Retry" i]'
      ],
      authMarkers: [
        'input[type="email"][name="email"]',
        'button[data-testid="continue-with-google"]'
      ]
    },
    perplexity: {
      id: "perplexity",
      name: "Perplexity",
      prefix: "/perp",
      url: "https://www.perplexity.ai/",
      matchHosts: ["www.perplexity.ai", "perplexity.ai"],
      inputSelectors: [
        '#ask-input',
        'div[contenteditable="true"][role="textbox"]',
        'textarea[placeholder*="Ask" i]',
        'textarea'
      ],
      sendSelectors: [
        'button[aria-label="Submit"]',
        'button[aria-label*="Send" i]',
        'button[data-testid="submit-button"]'
      ],
      stopSelectors: [
        'button[aria-label*="Stop" i]'
      ],
      responseSelectors: [
        'div[dir="auto"].prose',
        '.prose',
        'main article'
      ],
      doneIndicators: [
        'button[aria-label*="Copy" i]',
        'button[aria-label*="Share" i]'
      ],
      authMarkers: []
    }
  };

  const CHALLENGE_MARKERS = [
    '#challenge-form',
    'iframe[src*="challenges.cloudflare.com"]',
    'iframe[title*="Cloudflare" i]',
    '#cf-challenge-running',
    '.cf-turnstile'
  ];

  root.COS_SITE_DRIVERS = SITE_DRIVERS;
  root.COS_CHALLENGE_MARKERS = CHALLENGE_MARKERS;
})(typeof globalThis !== "undefined" ? globalThis : window);
