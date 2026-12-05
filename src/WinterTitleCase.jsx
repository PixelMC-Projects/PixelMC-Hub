import React, { useLayoutEffect, useRef } from "react";
import { BookmarkCheck, Check, ChevronLeft, ChevronRight, EyeOff, Lock, Sparkles, Tag, Users } from "lucide-react";
import { EDITION_THEMES, player, titles } from "./data.js";
import { COMMUNITY_PLAYERS } from "./community/demo.js";
import { titleIcons } from "./title-icons.js";
import PlayerHead from "./PlayerHead.jsx";
import PlayerAvatar2D from "./changelog/PlayerAvatar2D.jsx";

// Sprite cell and optical offset, measured from the opaque artwork in each cell.
const pinCells = {
  dew: [0, -3.26, -1.09], star: [1, -1.09, -0.27], wood: [2, 1.63, -1.36], moon: [3, 3.26, -1.90],
  harvest: [4, -0.82, 0.54], mountain: [5, 1.09, 0], dawn: [6, 1.90, 1.36], cloud: [7, 2.45, 0],
};

function atlasPosition(cell) {
  return `${cell % 4 * 100 / 3}% ${Math.floor(cell / 4) * 100}%`;
}

function formatSerial(serial) {
  return `No.${String(serial).padStart(3, "0")}`;
}

function fellowCollectors(title) {
  if (!title) return [];
  const seed = Array.from(title.id).reduce((sum, ch) => sum + ch.charCodeAt(0), 0);
  const others = COMMUNITY_PLAYERS.filter(item => !item.isSelf);
  const count = Math.min(4, Math.max(2, Math.min(others.length, title.holders || 4)));
  const picks = [];
  for (let i = 0; i < count; i++) {
    picks.push(others[(seed + i * 3) % others.length]);
  }
  return picks;
}

export function EditionOrnament({ theme }) {
  if (theme === "vermilion") {
    return (
      <svg className="edition-watermark is-vermilion" viewBox="0 0 240 160" fill="none" aria-hidden="true">
        <circle cx="176" cy="84" r="64" stroke="currentColor" strokeWidth="1" strokeDasharray="3 5" opacity="0.45" />
        <circle cx="176" cy="84" r="46" stroke="currentColor" strokeWidth="1.2" opacity="0.55" />
        <path d="M176 34 C198 46 206 64 206 84 C206 104 198 122 176 134 C154 122 146 104 146 84 C146 64 154 46 176 34 Z" stroke="currentColor" strokeWidth="1.2" opacity="0.6" />
        <path d="M176 34 V134 M146 84 H206" stroke="currentColor" strokeWidth="0.9" opacity="0.4" />
        <path d="M162 28 H190 M166 140 H186 M176 140 V154" stroke="currentColor" strokeWidth="1.4" opacity="0.55" />
        <path d="M22 132 Q42 118 62 132 T102 132 T142 132" stroke="currentColor" strokeWidth="1.1" opacity="0.38" />
        <path d="M36 144 Q56 132 76 144 T116 144" stroke="currentColor" strokeWidth="0.9" opacity="0.28" />
      </svg>
    );
  }
  if (theme === "frost") {
    return (
      <svg className="edition-watermark is-frost" viewBox="0 0 240 160" fill="none" aria-hidden="true">
        <g stroke="currentColor" strokeLinecap="round" opacity="0.55">
          <circle cx="174" cy="84" r="56" strokeWidth="0.9" strokeDasharray="2 5" opacity="0.45" />
          <path d="M174 30 V138 M120 84 H228 M136 46 L212 122 M212 46 L136 122" strokeWidth="1.2" />
          <path d="M166 42 L174 50 L182 42 M166 126 L174 118 L182 126 M132 76 L140 84 L132 92 M216 76 L208 84 L216 92" strokeWidth="1.2" />
          <polygon points="174,64 191,74 191,94 174,104 157,94 157,74" strokeWidth="1.1" opacity="0.7" />
        </g>
        <g stroke="currentColor" strokeLinecap="round" opacity="0.32">
          <path d="M46 116 V142 M33 129 H59 M37 120 L55 138 M55 120 L37 138" strokeWidth="1" />
        </g>
      </svg>
    );
  }
  if (theme === "starlight") {
    return (
      <svg className="edition-watermark is-starlight" viewBox="0 0 240 160" fill="none" aria-hidden="true">
        <ellipse cx="172" cy="86" rx="68" ry="30" transform="rotate(-18 172 86)" stroke="currentColor" strokeWidth="1" opacity="0.5" />
        <ellipse cx="172" cy="86" rx="52" ry="52" stroke="currentColor" strokeWidth="0.9" strokeDasharray="2 6" opacity="0.42" />
        <circle cx="172" cy="86" r="24" stroke="currentColor" strokeWidth="1.1" opacity="0.45" />
        <path d="M172 48 L176 82 L210 86 L176 90 L172 124 L168 90 L134 86 L168 82 Z" fill="currentColor" opacity="0.22" />
        <path d="M42 128 L76 106 L108 118 L142 96" stroke="currentColor" strokeWidth="0.9" strokeDasharray="2 3" opacity="0.38" />
        <circle cx="42" cy="128" r="2" fill="currentColor" opacity="0.6" />
        <circle cx="76" cy="106" r="2.3" fill="currentColor" opacity="0.65" />
        <circle cx="108" cy="118" r="1.8" fill="currentColor" opacity="0.55" />
      </svg>
    );
  }
  return null;
}

export function WinterTitlePin({ title }) {
  const sprite = Object.hasOwn(pinCells, title.style) && pinCells[title.style];
  if (!sprite) {
    const Icon = titleIcons[title.icon] || Tag;
    const editionTheme = title.editionTheme || "";
    return <span className={`case-pin case-pin-fallback${editionTheme ? ` is-edition-${editionTheme}` : ""}`} aria-hidden="true">
      <Icon strokeWidth={1.85} />
    </span>;
  }
  const [cell, offsetX, offsetY] = sprite;
  return <span aria-hidden="true" className="case-pin"><span className="case-pin-art" style={{
    backgroundPosition: atlasPosition(cell),
    translate: `${offsetX}% ${offsetY}%`,
  }} /></span>;
}

function AcquisitionTicket({ title }) {
  const date = title.owned && title.date;
  const parts = date && /^(\d{4})[/-](\d{2})[/-](\d{2})$/.exec(date);
  return <div className="album-acquisition">
    <div className="album-ticket-copy">
      <h3>{title.owned ? "获得方式" : "解锁条件"}</h3>
      <p className="case-condition">{title.condition}</p>
    </div>
    {date ? <div className="album-ticket-stub">
      {typeof title.serial === "number" && <em className="album-serial">{formatSerial(title.serial)}</em>}
      <time dateTime={date.replaceAll("/", "-")}>
        {parts ? <><small>{parts[1]}</small><strong>{parts[2]}.{parts[3]}</strong></> : date}
      </time>
      <span>入藏</span>
    </div> : !title.owned && <div className="album-ticket-stub"><Lock size={16}/><span>未解锁</span></div>}
  </div>;
}

function FellowCollectorsStrip({ title, onOpenProfile }) {
  const fellows = fellowCollectors(title);
  const total = typeof title.holders === "number" ? title.holders : fellows.length;
  const shown = fellows.length;
  const heading = title.owned ? "同藏旅人" : "已解锁旅人";
  const allShown = title.owned && shown > 0 && shown >= total - 1;
  let summary;
  if (total <= 0) {
    summary = <>暂无人解锁，等待首位旅人</>;
  } else if (total === 1 && title.owned) {
    summary = <>目前仅你一人珍藏</>;
  } else if (shown === 0) {
    summary = <>全服共 <b>{total}</b> 位旅人珍藏（其余未公开）</>;
  } else if (allShown) {
    summary = <>共 <b>{total}</b> 位旅人珍藏</>;
  } else {
    summary = <>等 <b>{total}</b> 位旅人{title.owned ? "共藏" : "已解锁"}</>;
  }
  return (
    <div className="album-fellows" aria-label="同藏旅人">
      <div className="album-fellows-head">
        <span><Users size={11} aria-hidden="true" /> {heading}</span>
        {shown > 0 && <small>点击头像查看称号库</small>}
      </div>
      <div className="album-fellows-row">
        {shown > 0 && (
          <div className="album-fellow-avatars">
            {fellows.map(member => (
              <button
                key={member.playerId}
                type="button"
                className="album-fellow-btn"
                title={`查看 ${member.name} 的公开资料与称号库`}
                onClick={() => onOpenProfile?.(member)}
              >
                <PlayerAvatar2D name={member.name} skin={member.skin ?? null} />
              </button>
            ))}
          </div>
        )}
        <span className="album-fellows-summary">{summary}</span>
      </div>
    </div>
  );
}

const pageSize = 6;

export default function WinterTitleCase({ title, items, onSelect, equipped, visible, toolbar, listKey, reduceMotion,
  emptyState, equipButton, visibility, titleText, onPreviewUnlock, onOpenProfile }) {
  const visibleCatalogue = titles.filter(item => item.owned || !item.retired);
  const ownedCount = visibleCatalogue.filter(item => item.owned).length;
  const limitedOwnedCount = visibleCatalogue.filter(item => item.owned && item.edition === "limited").length;
  const page = Math.floor(Math.max(0, items.indexOf(title)) / pageSize);
  const pages = Math.ceil(items.length / pageSize);
  const start = page * pageSize;
  const tray = useRef(null);
  const previousView = useRef(null);
  useLayoutEffect(() => {
    const previous = previousView.current;
    previousView.current = { listKey, page };
    if (!previous || !tray.current || reduceMotion) return;
    let from;
    if (previous.listKey !== listKey) {
      from = { opacity:.45 };
    } else if (previous.page !== page) {
      from = { opacity:.55, transform:`translateX(${page > previous.page ? 8 : -8}px)` };
    } else {
      return;
    }
    const motion = tray.current.animate([from, { opacity:1, transform:"none" }], { duration:200, easing:"ease-out" });
    return () => motion.cancel();
  }, [listKey, page, reduceMotion]);
  function turnPage(step) {
    const next = items[(page + step) * pageSize];
    if (next) {
      onSelect(next.id);
    }
  }
  const wearing = title && equipped === title.id;
  const etching = title && Object.hasOwn(pinCells, title.style) ? pinCells[title.style][0] : 5;
  const StatusIcon = wearing ? visible ? Check : EyeOff : Tag;
  const editionMeta = title?.editionTheme ? EDITION_THEMES[title.editionTheme] : null;
  const isLimited = Boolean(title?.edition === "limited" && editionMeta);

  return <section className="winter-title-case" aria-label="我的称号">
    <header className="case-heading">
      <h1>我的称号</h1>
      <div className="case-heading-meta">
        <span>已收藏 <b>{ownedCount}</b> / {visibleCatalogue.length}{limitedOwnedCount > 0 ? ` · 典藏 ${limitedOwnedCount} 枚` : ""}</span>
        {onPreviewUnlock && title && <button type="button" className="case-demo-toast-btn" onClick={() => onPreviewUnlock(title)}>
          <Sparkles size={12} aria-hidden="true" />
          预览获得提示
        </button>}
      </div>
    </header>
    <div className="album-binding">
      <div className="album-cover">
        <div className="case-lid">
          <div className="album-inscription">
            <div className="case-player"><PlayerHead name={player.name}/></div>
            <div className="album-identity">
              <div className="album-signature">{player.name}</div>
              {title && <strong key={title.id} className="album-preview-title">{titleText}</strong>}
              <span className="album-preview-label" key={`${title?.id}-${wearing}-${visible}`}>
                <StatusIcon size={13} aria-hidden="true"/>
                {title ? wearing ? visible ? "正在佩戴" : "已佩戴 · 已隐藏" : "试戴预览" : "称号收藏匣"}
              </span>
            </div>
          </div>
        </div>
      </div>
      <div className="case-bar" role="group" aria-label="筛选与显示">{toolbar}</div>
      <div className="album-book">
        {title ? <div className="album-spread">
          <section className="album-display" aria-label="称号陈列">
            <div className="case-pins" ref={tray}>
              {items.slice(start, start + pageSize).map(item => {
                const itemLimited = item.edition === "limited";
                return <button key={item.id} type="button"
                  className={`case-slot${item.owned ? "" : " is-locked"}${itemLimited ? " is-limited" : ""}`}
                  data-edition-theme={item.editionTheme || undefined}
                  aria-pressed={title.id === item.id}
                  aria-label={item.name + (equipped === item.id ? "，已佩戴" : item.owned ? "" : "，未获得")}
                  onClick={() => onSelect(item.id)}>
                  <span className="album-pin-mount"><WinterTitlePin title={item}/></span>
                  <span className="case-caption">
                    <strong className="case-title">{item.name}</strong>
                    <small>{item.category} · {item.rarity}</small>
                    <span className="case-badges">
                      {itemLimited && <i className="case-edition-pill"><Sparkles size={9}/>典藏</i>}
                      {equipped === item.id ? <em><Check size={11}/>已佩戴</em>
                        : !item.owned ? <em><Lock size={10}/>未获得</em> : null}
                    </span>
                  </span>
                </button>;
              })}
            </div>
            <nav className="album-index" aria-label="称号翻页">
              <span>{start + 1}–{Math.min(start + pageSize, items.length)} / {items.length} 枚</span>
              {pages > 1 && <div>
                <button type="button" aria-label="上一页称号" disabled={page === 0} onClick={() => turnPage(-1)}><ChevronLeft size={16}/></button>
                <span aria-live="polite">第 {page + 1} / {pages} 页</span>
                <button type="button" aria-label="下一页称号" disabled={page + 1 >= pages} onClick={() => turnPage(1)}><ChevronRight size={16}/></button>
              </div>}
            </nav>
          </section>
          <article
            className={`case-record${isLimited ? " is-limited-folio" : ""}`}
            data-edition-theme={isLimited ? title.editionTheme : undefined}
            aria-label="称号详情"
          >
            <div className="album-bookplate-frame" aria-hidden="true">
              <i className="bp-corner tl" /><i className="bp-corner tr" />
              <i className="bp-corner bl" /><i className="bp-corner br" />
            </div>
            {isLimited && (
              <div className={`album-edition-fx is-${title.editionTheme}`} key={`fx-${title.id}`} aria-hidden="true">
                <span className="edition-fx-sweep" />
                <span className="edition-fx-spark s1" />
                <span className="edition-fx-spark s2" />
                <span className="edition-fx-spark s3" />
                <span className="edition-fx-spark s4" />
              </div>
            )}
            {isLimited && <EditionOrnament theme={title.editionTheme} />}
            <div className="album-story" key={title.id}>
              <div className="album-entry-heading">
                <div className="album-entry-name">
                  <div className="album-provenance">
                    {isLimited ? <Sparkles size={13}/> : <BookmarkCheck size={14}/>}
                    <span>{isLimited ? `${editionMeta.subtitle} · ${editionMeta.label}` : `${title.category} · ${title.rarity}`}</span>
                    {isLimited && <em className="album-edition-tag">{editionMeta.tag}</em>}
                  </div>
                  <h2>{title.name}</h2>
                </div>
                <span className="album-entry-pin"><WinterTitlePin title={title}/></span>
              </div>
              <p className="album-description">{title.description}</p>
              <AcquisitionTicket title={title}/>
              <div className="album-lower-stage">
                <FellowCollectorsStrip title={title} onOpenProfile={onOpenProfile} />
                {isLimited ? (
                  <div className="album-wax-seal" key={`seal-${title.id}`} aria-hidden="true">
                    <span className="wax-seal-ring">
                      <b>{editionMeta.seal.slice(0, 2)}</b>
                      <b>{editionMeta.seal.slice(2, 4)}</b>
                    </span>
                  </div>
                ) : (
                  <span key={title.id} className="album-etching" aria-hidden="true" style={{maskPosition:atlasPosition(etching)}} />
                )}
              </div>
            </div>
            <div className="album-endpiece">
              <div className="album-settings">
                <div className="case-action">{equipButton}</div>
                {visibility}
              </div>
            </div>
          </article>
        </div> : emptyState}
      </div>
    </div>
    <div className="album-foot-rule" aria-hidden="true"><i/></div>
  </section>;
}
