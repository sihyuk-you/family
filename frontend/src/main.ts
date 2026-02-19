import './style.css'

type TabKey = 'chat' | 'photos' | 'calendar' | 'info' | 'more'
type SeenScope = 'CHAT' | 'PHOTOS' | 'CALENDAR' | 'INFO'
type RepeatType = 'NONE' | 'WEEKLY' | 'MONTHLY' | 'YEARLY'
type MediaType = 'PHOTO' | 'VIDEO'
type ChatMessageType = 'TEXT' | 'PHOTO' | 'VIDEO' | 'LOCATION'
type HolidayRecord = { date?: string; start?: Date; type?: string }
type HolidayProvider = { getHolidays: (year: number) => HolidayRecord[] }

type UserRole = 'ADMIN' | 'USER'
type UserStatus = 'PENDING' | 'APPROVED'

interface FamilySummary {
  familyId: string
  familyName: string
}

interface MeResponse {
  userId: string
  name: string
  phone: string
  nickname: string
  role: UserRole
  status: UserStatus
  families: FamilySummary[]
}

interface BadgeResponse {
  chatNew: boolean
  photosNew: boolean
  calendarNew: boolean
  infoNew: boolean
}

interface MemberSummary {
  userId: string
  name: string
  nickname: string
  role: UserRole
  colorHex: string
}

interface RoomSummary {
  roomId: string
  roomName: string
  lastMessagePreview: string
  lastMessageAt: string
  hasNew: boolean
}

interface Message {
  id: number
  senderUserId: string
  senderName: string
  type: ChatMessageType
  text: string | null
  attachmentPhotoId: string | null
  photoThumbnailUrl: string | null
  photoOriginalUrl: string | null
  photoInAlbum: boolean
  locationLat: number | null
  locationLng: number | null
  createdAt: string
}

interface Photo {
  photoId: string
  thumbnailUrl: string
  originalUrl: string
  mediaType: MediaType
  uploaderUserId: string
  uploaderName: string
  createdAt: string
  familyIds: string[]
}

interface CalendarDot {
  date: string
  colors: string[]
}

interface CalendarItem {
  seriesId: string
  title: string
  time: string | null
  responsibleUserId: string | null
  responsibleName: string
  colorHex: string
  note: string | null
  familyIds: string[]
  hasNew: boolean
}

interface CalendarResponse {
  month: string
  selectedDate: string
  dots: CalendarDot[]
  items: CalendarItem[]
}

interface ScheduleSeriesResponse {
  seriesId: string
  title: string
  startDate: string
  time: string | null
  repeatType: RepeatType
  responsibleUserId: string | null
  note: string | null
  familyIds: string[]
  updatedAt: string
}

interface FamilyInfoItem {
  itemId: string
  title: string
  value: string
  pinned: boolean
  sortOrder: number
  updatedBy: string
  updatedAt: string
  hasNew: boolean
}

interface AdminFamily {
  familyId: string
  name: string
  memberCount: number
}

interface AdminUser {
  userId: string
  name: string
  phone: string
  nickname: string
  role: UserRole
  status: UserStatus
}

interface UserFamiliesResponse {
  familyIds: string[]
}

interface LoginResponse {
  approved: boolean
  message: string
}

const API_BASE = import.meta.env.VITE_API_BASE ?? '/api/v1'
const appRoot = document.querySelector<HTMLDivElement>('#app') as HTMLDivElement
const PHOTO_PAGE_SIZE = 30
const SCHEDULE_DOT_COLORS = ['#ef4444', '#22c55e', '#3b82f6', '#a855f7'] as const

const state: {
  me: MeResponse | null
  activeTab: TabKey
  selectedFamilyId: string | null
  members: MemberSummary[]
  badges: BadgeResponse
  rooms: RoomSummary[]
  selectedRoomId: string | null
  selectedRoomName: string
  messages: Message[]
  photos: Photo[]
  photosCursor: string | null
  photosHasMore: boolean
  photosLoading: boolean
  calendar: CalendarResponse | null
  calendarHolidayDates: Set<string>
  selectedMonth: string
  selectedDate: string
  infoItems: FamilyInfoItem[]
  infoSearchKeyword: string
  infoSelectedItemId: string | null
  adminFamilies: AdminFamily[]
  adminUsers: AdminUser[]
  chatRoomHeaderExpanded: boolean
  chatMediaActionsExpanded: boolean
  loading: boolean
} = {
  me: null,
  activeTab: 'chat',
  selectedFamilyId: null,
  members: [],
  badges: { chatNew: false, photosNew: false, calendarNew: false, infoNew: false },
  rooms: [],
  selectedRoomId: null,
  selectedRoomName: '',
  messages: [],
  photos: [],
  photosCursor: null,
  photosHasMore: true,
  photosLoading: false,
  calendar: null,
  calendarHolidayDates: new Set<string>(),
  selectedMonth: nowMonth(),
  selectedDate: nowDate(),
  infoItems: [],
  infoSearchKeyword: '',
  infoSelectedItemId: null,
  adminFamilies: [],
  adminUsers: [],
  chatRoomHeaderExpanded: false,
  chatMediaActionsExpanded: false,
  loading: false,
}

let toastTimer: number | null = null
let roomsPoller: number | null = null
let roomMessagesPoller: number | null = null
let badgePoller: number | null = null
let layoutResizeBound = false
let koreanHolidayProviderPromise: Promise<HolidayProvider | null> | null = null
const holidayMonthCache = new Map<string, Set<string>>()

function nowMonth(): string {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
}

function nowDate(): string {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

function getScheduleDotColor(index: number): string {
  return SCHEDULE_DOT_COLORS[index % SCHEDULE_DOT_COLORS.length]
}

function syncLayoutHeights(): void {
  const root = document.documentElement
  const header = document.querySelector<HTMLElement>('.header')
  const bottom = document.querySelector<HTMLElement>('.bottom')
  if (header) {
    root.style.setProperty('--header-height', `${header.offsetHeight}px`)
  }
  if (bottom) {
    root.style.setProperty('--bottom-nav-height', `${bottom.offsetHeight}px`)
  }
}

function toast(message: string, isError = false): void {
  const node = document.querySelector<HTMLDivElement>('#toast')
  if (!node) return
  node.textContent = message
  node.classList.add('show')
  node.classList.toggle('error', isError)
  if (toastTimer !== null) {
    window.clearTimeout(toastTimer)
  }
  toastTimer = window.setTimeout(() => {
    node.classList.remove('show')
    node.classList.remove('error')
  }, 1800)
}

async function apiFetch<T>(path: string, init: RequestInit = {}, isMultipart = false): Promise<T> {
  const headers: Record<string, string> = {}
  if (!isMultipart) {
    headers['Content-Type'] = 'application/json'
  }

  const response = await fetch(`${API_BASE}${path}`, {
    credentials: 'include',
    ...init,
    headers: {
      ...headers,
      ...(init.headers ?? {}),
    },
  })

  if (response.status === 401) {
    state.me = null
    stopPollers()
    render()
    throw new Error('로그인이 필요합니다.')
  }

  if (!response.ok) {
    let message = `요청 실패 (${response.status})`
    try {
      const err = (await response.json()) as { message?: string }
      if (err.message) {
        message = err.message
      }
    } catch {
      // ignore
    }
    throw new Error(message)
  }

  if (response.status === 204) {
    return undefined as T
  }

  return (await response.json()) as T
}

async function safe<T>(fn: () => Promise<T>, onError?: (e: Error) => void): Promise<T | null> {
  try {
    return await fn()
  } catch (error) {
    const e = error as Error
    toast(e.message, true)
    onError?.(e)
    return null
  }
}

function render(): void {
  if (!state.me) {
    renderLogin()
    return
  }

  const familyOptions = state.me.families
    .map((f) => `<option value="${f.familyId}" ${state.selectedFamilyId === f.familyId ? 'selected' : ''}>${escapeHtml(f.familyName)}</option>`)
    .join('')
  const appClass = state.activeTab === 'chat' && state.selectedRoomId ? 'app app-chat-room' : 'app'
  const mainClass = state.activeTab === 'chat' && state.selectedRoomId ? 'main main-chat-room' : 'main'

  appRoot.innerHTML = `
    <div class="${appClass}">
      <div class="header">
        <div class="header-inner">
          <div class="brand">
            <div class="logo">F</div>
            <div class="stack" style="gap:2px">
              <div style="font-weight:1000; font-size:14px">${tabTitle(state.activeTab)}</div>
            </div>
          </div>
          <div class="header-actions">
            <select class="family" id="familySelect" aria-label="Family 선택">${familyOptions}</select>
          </div>
        </div>
      </div>
      <main class="${mainClass}" id="mainContent">
        ${renderTabContent()}
      </main>
      ${renderBottomNav()}
    </div>
    <div id="toast" class="toast"></div>
    <div id="modal" class="modal"></div>
  `

  bindEvents()
  syncLayoutHeights()
  if (!layoutResizeBound) {
    window.addEventListener('resize', syncLayoutHeights)
    layoutResizeBound = true
  }
}

function renderLogin(): void {
  appRoot.innerHTML = `
    <div class="login-wrap">
      <div class="login-card">
        <div class="login-title">Family</div>
        <p class="small" style="margin-bottom:12px">관리자가 등록한 계정으로 로그인하세요. (이름 + 전화번호)</p>
        <div class="stack">
          <div class="field">
            <label>이름</label>
            <input id="loginName" placeholder="예: 김민수" />
          </div>
          <div class="field">
            <label>전화번호</label>
            <input id="loginPhone" placeholder="예: 010-1111-1111" />
          </div>
          <button class="btn primary full" id="loginButton">로그인</button>
          <div class="small">샘플 관리자: 관리자 / 010-0000-0000</div>
        </div>
      </div>
    </div>
    <div id="toast" class="toast"></div>
  `

  const phoneInput = document.querySelector<HTMLInputElement>('#loginPhone')
  bindPhoneAutoFormat(phoneInput)

  const button = document.querySelector<HTMLButtonElement>('#loginButton')
  button?.addEventListener('click', async () => {
    const name = (document.querySelector<HTMLInputElement>('#loginName')?.value ?? '').trim()
    const phone = formatPhoneNumber(phoneInput?.value ?? '')
    if (phoneInput) {
      phoneInput.value = phone
    }

    if (!name || !phone) {
      toast('이름/전화번호를 입력하세요.', true)
      return
    }

    const res = await safe(() =>
      apiFetch<LoginResponse>('/auth/login', {
        method: 'POST',
        body: JSON.stringify({ name, phone }),
      }),
    )
    if (!res) return

    toast('로그인되었습니다.')
    await bootstrap()
  })
}

function renderTabContent(): string {
  if (!state.selectedFamilyId) {
    return '<div class="card pad"><div class="empty">접근 가능한 Family가 없습니다.</div></div>'
  }

  switch (state.activeTab) {
    case 'chat':
      return renderChat()
    case 'photos':
      return renderPhotos()
    case 'calendar':
      return renderCalendar()
    case 'info':
      return renderInfo()
    case 'more':
      return renderMore()
  }
}

function renderBottomNav(): string {
  return `
    <div class="bottom">
      <div class="bottom-inner">
        ${renderNavButton('chat', '💬', '채팅', state.badges.chatNew)}
        ${renderNavButton('photos', '🖼️', '사진', state.badges.photosNew)}
        ${renderNavButton('calendar', '📅', '일정', state.badges.calendarNew)}
        ${renderNavButton('info', '📌', '정보', state.badges.infoNew)}
        ${renderNavButton('more', '☰', '설정', false)}
      </div>
    </div>
  `
}

function renderNavButton(tab: TabKey, icon: string, label: string, showNew: boolean): string {
  const active = state.activeTab === tab ? 'active' : ''
  return `
    <button class="navbtn ${active}" data-action="tab" data-tab="${tab}">
      <div class="icon">${icon}</div>
      <div>${label}</div>
      ${showNew ? '<div class="pill">NEW</div>' : ''}
    </button>
  `
}

function renderChat(): string {
  if (state.selectedRoomId) {
    const roomHeaderDetail = state.chatRoomHeaderExpanded
      ? `
        <div class="sep"></div>
        <div class="row" style="justify-content:flex-end; gap:8px">
          <button class="btn danger tiny" data-action="leave-room">나가기</button>
          <button class="btn tiny" data-action="open-add-room-members">가족 추가</button>
          <button class="btn tiny" data-action="rename-room">방 제목 변경</button>
          <button class="btn danger tiny" data-action="delete-room">방 삭제</button>
        </div>
      `
      : ''

    return `
      <div class="chat-room-layout">
        <div class="card pad chat-room-info-card">
          <div class="row">
            <div class="cell-title ellipsis chat-room-title">${escapeHtml(state.selectedRoomName)}</div>
            <div class="row" style="gap:8px">
              <button class="btn ghost tiny" data-action="back-room-list">목록</button>
              <button class="btn tiny" data-action="toggle-room-header">
                ${state.chatRoomHeaderExpanded ? '▲' : '▼'}
              </button>
            </div>
          </div>
          ${roomHeaderDetail}
        </div>

        <div class="card chat-message-card">
          <div id="chatMessageList" class="list chat-message-list">${renderChatMessagesHtml()}</div>
        </div>

        <div class="card pad chat-input-card">
          <div class="stack chat-input-stack">
            ${
              state.chatMediaActionsExpanded
                ? `
            <div class="row chat-media-row">
              <label class="btn tiny chat-media-upload-btn" style="cursor:pointer">
                사진
                <input id="chatPhotoInput" type="file" accept="image/*" style="display:none" />
              </label>
            </div>
            `
                : ''
            }
            <div class="row chat-input-main-row">
              <button class="btn tiny icon-only" data-action="toggle-chat-media">
                ${state.chatMediaActionsExpanded ? '▼' : '▲'}
              </button>
              <input id="messageInput" style="flex:1" placeholder="메시지 입력..." />
              <button class="btn primary tiny send-btn" data-action="send-text">전송</button>
            </div>
          </div>
        </div>
      </div>
    `
  }

  return `
    <div class="card pad create-room-card">
      <button class="btn primary create-room-cta full" data-action="create-room">방 만들기</button>
    </div>

    <div class="card">
      <div id="chatRoomList" class="list">${renderChatRoomItemsHtml()}</div>
    </div>
  `
}

function renderChatMessagesHtml(): string {
  const messagesHtml = state.messages
    .map((m) => {
      const content = renderMessageContent(m)
      const memberColorHex = getMemberColorHex(m.senderUserId)
      const bubbleBg = toRgba(memberColorHex, 0.2)
      const bubbleBorder = toRgba(memberColorHex, 0.45)
      const isMine = state.me?.userId === m.senderUserId
      return `
          <div class="cell chat-message-cell">
            <div class="row chat-message-row ${isMine ? 'own' : ''}" style="flex:1">
              <div class="meta chat-message-meta">
                <div class="chat-message-meta-head">
                  <span class="chat-sender-name">${escapeHtml(m.senderName)}</span>
                  <span class="small">${formatTime(m.createdAt)}</span>
                </div>
                <div class="message-bubble" style="background:${bubbleBg}; border-color:${bubbleBorder}">${content}</div>
              </div>
            </div>
          </div>
        `
    })
    .join('')
  return messagesHtml || '<div class="empty">메시지가 없습니다.</div>'
}

function renderChatRoomItemsHtml(): string {
  const roomsHtml = state.rooms
    .map(
      (room) => `
      <button class="cell" data-action="open-room" data-room-id="${room.roomId}" data-room-name="${escapeHtml(room.roomName)}">
        <div class="row" style="flex:1; justify-content:flex-start; gap:12px">
          <div class="avatar">${escapeHtml(room.roomName.slice(0, 1))}</div>
          <div class="meta">
            <div class="cell-title ellipsis">${escapeHtml(room.roomName)}</div>
            <div class="cell-sub ellipsis">${escapeHtml(room.lastMessagePreview || '메시지 없음')}</div>
          </div>
        </div>
        ${room.hasNew ? '<span class="badge new">NEW</span>' : `<span class="badge">${formatDateShort(room.lastMessageAt)}</span>`}
      </button>
    `,
    )
    .join('')
  return roomsHtml || '<div class="empty">생성된 방이 없습니다.</div>'
}

function renderMessageContent(m: Message): string {
  if (m.type === 'TEXT') return escapeHtml(m.text ?? '')
  if (m.type === 'LOCATION') {
    const lat = m.locationLat ?? 0
    const lng = m.locationLng ?? 0
    return `<a href="https://maps.google.com/?q=${lat},${lng}" target="_blank" rel="noreferrer">위치 보기 (${lat}, ${lng})</a>`
  }
  if (m.type === 'VIDEO') {
    return '<span class="chip">동영상은 현재 지원하지 않습니다.</span>'
  }
  if (m.type === 'PHOTO') {
    if (!m.photoThumbnailUrl || !m.photoOriginalUrl) {
      return '<span class="chip">🖼 사진</span>'
    }
    return `
      <button
        class="chat-photo-button"
        data-action="open-photo"
        data-original="${escapeHtml(m.photoOriginalUrl)}"
        data-media-type="PHOTO"
        data-photo-id="${escapeHtml(m.attachmentPhotoId ?? '')}"
        data-allow-delete="0"
        data-allow-add-album="${m.photoInAlbum ? '0' : '1'}"
        data-uploader-name="${escapeHtml(m.senderName)}"
        data-created-at="${escapeHtml(m.createdAt)}"
      >
        <img class="chat-photo-thumb" src="${escapeHtml(m.photoThumbnailUrl)}" alt="chat photo" loading="lazy" />
      </button>
    `
  }
  return ''
}

function getMemberColorHex(userId: string): string {
  return state.members.find((m) => m.userId === userId)?.colorHex ?? '#3b82f6'
}

function toRgba(hex: string, alpha: number): string {
  const normalized = hex.trim().replace('#', '')
  if (!/^[0-9a-fA-F]{6}$/.test(normalized)) {
    return `rgba(59, 130, 246, ${alpha})`
  }

  const r = Number.parseInt(normalized.slice(0, 2), 16)
  const g = Number.parseInt(normalized.slice(2, 4), 16)
  const b = Number.parseInt(normalized.slice(4, 6), 16)
  return `rgba(${r}, ${g}, ${b}, ${alpha})`
}

function renderPhotoGalleryItemsHtml(): string {
  const photosOnly = state.photos.filter((p) => p.mediaType === 'PHOTO')
  const gallery = photosOnly
    .map(
      (p) => `
      <button
        class="thumb"
        data-action="open-photo"
        data-original="${escapeHtml(p.originalUrl)}"
        data-photo-id="${p.photoId}"
        data-media-type="PHOTO"
        data-uploader-name="${escapeHtml(p.uploaderName)}"
        data-created-at="${escapeHtml(p.createdAt)}"
      >
        <img src="${escapeHtml(p.thumbnailUrl)}" alt="photo" loading="lazy" />
      </button>
    `,
    )
    .join('')
  return gallery || '<div class="empty">업로드된 사진이 없습니다.</div>'
}

function renderPhotosLoadStatusHtml(): string {
  if (state.photosLoading && state.photos.length > 0) {
    return '<div class="small" style="text-align:center; padding:8px 0;">더 불러오는 중...</div>'
  }
  return ''
}

function renderPhotos(): string {
  return `
    <div class="card pad create-room-card">
      <label class="btn primary create-room-cta full" style="cursor:pointer">
        사진 올리기
        <input id="photoUploadInput" type="file" accept="image/*" multiple style="display:none" />
      </label>
    </div>

    <div class="card pad">
      <div id="photoGallery" class="gallery">${renderPhotoGalleryItemsHtml()}</div>
      <div id="photosLoadStatus">${renderPhotosLoadStatusHtml()}</div>
    </div>
  `
}

function renderCalendar(): string {
  const monthText = state.selectedMonth
  const dotsByDate = new Map<string, string[]>()
  state.calendar?.dots.forEach((d) => {
    dotsByDate.set(
      d.date,
      d.colors.map((_, index) => getScheduleDotColor(index)),
    )
  })

  const gridHtml = buildMonthGrid(monthText, dotsByDate, state.selectedDate, state.calendarHolidayDates)
  const itemHtml = (state.calendar?.items ?? [])
    .map(
      (item, index) => `
      <div class="cell calendar-item-cell">
        <div class="meta">
          <div class="cell-title calendar-item-title">
            <span class="item-color-dot" style="background:${getScheduleDotColor(index)}"></span>
            ${escapeHtml(item.title)} ${item.time ? escapeHtml(item.time.slice(0, 5)) : ''}
          </div>
        </div>
        <div class="inline-actions calendar-item-actions">
          <button class="btn tiny" data-action="edit-schedule" data-series-id="${item.seriesId}">수정</button>
          <button class="btn danger tiny" data-action="delete-schedule" data-series-id="${item.seriesId}">삭제</button>
        </div>
      </div>
    `,
    )
    .join('')

  return `
    <div class="card pad">
      <div class="cal-head">
        <button class="btn" data-action="prev-month" style="height:44px; width:76px">◀</button>
        <div class="cal-title">${escapeHtml(formatMonthTitle(monthText))}</div>
        <button class="btn" data-action="next-month" style="height:44px; width:76px">▶</button>
      </div>
      <div class="sep"></div>
      ${gridHtml}
    </div>

    <div class="card pad">
      <div class="row">
        <h2>일정 : ${escapeHtml(state.selectedDate)}</h2>
        <button class="btn primary" data-action="add-schedule" style="height:44px">+ 추가</button>
      </div>
      <div class="sep"></div>
      <div class="list">${itemHtml || '<div class="empty">해당 날짜 일정이 없습니다.</div>'}</div>
    </div>
  `
}

function renderInfo(): string {
  const keyword = escapeHtml(state.infoSearchKeyword)
  const { ordered } = getFilteredInfoItems()
  return `
    <div class="card pad create-room-card">
      <button class="btn primary create-room-cta full" data-action="open-add-info-modal">정보 등록하기</button>
    </div>

    <div class="card pad">
      <div class="field" style="margin:0">
        <label>검색</label>
        <input id="infoSearchInput" value="${keyword}" placeholder="키워드로 바로 검색" />
      </div>
    </div>

    <div class="card">
      <div id="infoList" class="list">${renderInfoTitleListHtml(ordered, state.infoSelectedItemId) || '<div class="empty">등록된 정보가 없습니다.</div>'}</div>
    </div>
  `
}

function renderInfoTitleListHtml(items: FamilyInfoItem[], selectedItemId: string | null): string {
  return items
    .map(
      (item, index) => `
      <button class="cell info-title-cell ${selectedItemId === item.itemId ? 'is-open' : ''}" data-action="open-info-item" data-item-id="${item.itemId}">
        <div class="meta">
          <div class="cell-title info-title-text">
            <span class="info-title-index">${items.length - index}.</span>
            <span>${item.pinned ? '📌 ' : ''}${escapeHtml(item.title)}</span>
          </div>
        </div>
      </button>
      ${selectedItemId === item.itemId ? renderInfoDetailHtml(item) : ''}
    `,
    )
    .join('')
}

function renderInfoDetailHtml(item: FamilyInfoItem): string {
  return `
    <div class="info-inline-detail">
      <div class="info-inline-value">${escapeHtml(item.value)}</div>
      <div class="inline-actions info-inline-actions">
        <button class="btn" data-action="edit-info" data-item-id="${item.itemId}">수정</button>
        <button class="btn danger" data-action="delete-info" data-item-id="${item.itemId}">삭제</button>
        <button class="btn" data-action="close-info-detail">닫기</button>
      </div>
    </div>
  `
}

function getFilteredInfoItems(): { pinned: FamilyInfoItem[]; normal: FamilyInfoItem[]; ordered: FamilyInfoItem[] } {
  const keyword = state.infoSearchKeyword.trim().toLowerCase()
  const filtered = keyword
    ? state.infoItems.filter((item) => `${item.title} ${item.value}`.toLowerCase().includes(keyword))
    : state.infoItems
  const pinned = filtered.filter((item) => item.pinned)
  const normal = filtered.filter((item) => !item.pinned)

  return {
    pinned,
    normal,
    ordered: [...pinned, ...normal],
  }
}

function renderMore(): string {
  const me = state.me
  if (!me) return ''

  const adminSection = me.role === 'ADMIN' ? renderAdminSection() : ''

  return `
    <div class="card pad">
      <div class="row">
        <div class="row" style="flex:1; justify-content:flex-start; gap:12px">
          <div class="avatar">${escapeHtml((me.nickname || me.name).slice(0, 1))}</div>
          <div class="meta">
            <div class="cell-title">${escapeHtml(me.name)} (${escapeHtml(me.nickname)})</div>
            <div class="cell-sub">${escapeHtml(me.phone)}</div>
          </div>
        </div>
        <span class="badge">${me.role}</span>
      </div>
    </div>

    <div class="card">
      <div class="list">
        <button class="cell" data-action="logout">
          <div class="meta"><div class="cell-title">로그아웃</div><div class="cell-sub">쿠키 삭제</div></div>
          <span class="badge">🚪</span>
        </button>
      </div>
    </div>

    ${adminSection}
  `
}

function renderAdminSection(): string {
  const families = state.adminFamilies
    .map(
      (f) => `
      <div class="cell">
        <div class="meta">
          <div class="cell-title">${escapeHtml(f.name)}</div>
          <div class="cell-sub">멤버: ${f.memberCount}명</div>
        </div>
        <button class="btn danger" data-action="delete-family" data-family-id="${f.familyId}">삭제</button>
      </div>
    `,
    )
    .join('')

  const users = state.adminUsers
    .map(
      (u) => `
      <button class="cell" data-action="edit-user" data-user-id="${u.userId}">
        <div class="meta">
          <div class="cell-title">${escapeHtml(u.name)} (${escapeHtml(u.nickname)})</div>
          <div class="cell-sub">${escapeHtml(u.phone)}</div>
        </div>
        <span class="badge">수정</span>
      </button>
    `,
    )
    .join('')

  return `
    <div class="card pad">
      <div class="row">
        <h2>관리자: Family</h2>
        <button class="btn primary" data-action="create-family">+ 생성</button>
      </div>
      <div class="sep"></div>
      <div class="list">${families || '<div class="empty">Family가 없습니다.</div>'}</div>
    </div>

    <div class="card pad">
      <div class="row">
        <h2>관리자: 사용자 관리</h2>
        <button class="btn primary" data-action="create-user">+ 사용자</button>
      </div>
      <div class="sep"></div>
      <div class="list">${users || '<div class="empty">사용자가 없습니다.</div>'}</div>
    </div>
  `
}

function buildMonthGrid(
  monthText: string,
  dotsByDate: Map<string, string[]>,
  selectedDate: string,
  holidayDates: Set<string>,
): string {
  const [yearStr, monthStr] = monthText.split('-')
  const year = Number(yearStr)
  const month = Number(monthStr)
  const today = nowDate()

  const first = new Date(year, month - 1, 1)
  const lastDate = new Date(year, month, 0).getDate()
  const startDow = first.getDay()

  const cells: string[] = []
  for (let i = 0; i < startDow; i += 1) {
    cells.push('<div></div>')
  }

  for (let day = 1; day <= lastDate; day += 1) {
    const d = `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
    const dow = new Date(year, month - 1, day).getDay()
    const isHoliday = dow === 0 || holidayDates.has(d)
    const dots = (dotsByDate.get(d) ?? [])
      .map((c) => `<span class="cal-dot" style="background:${c}"></span>`)
      .join('')
    const classes = ['day']
    if (selectedDate === d) classes.push('selected-day')
    if (today === d) classes.push('current-day')
    if (isHoliday) classes.push('holiday')
    const cls = classes.join(' ')
    cells.push(`<button class="${cls}" data-action="select-date" data-date="${d}"><div class="n">${day}</div><div class="dots">${dots}</div></button>`)
  }

  return `
    <div class="cal-grid">
      <div class="cal-dow sun">일</div><div class="cal-dow">월</div><div class="cal-dow">화</div><div class="cal-dow">수</div><div class="cal-dow">목</div><div class="cal-dow">금</div><div class="cal-dow">토</div>
      ${cells.join('')}
    </div>
  `
}

async function loadKoreanHolidayProvider(): Promise<HolidayProvider | null> {
  if (!koreanHolidayProviderPromise) {
    koreanHolidayProviderPromise = import('date-holidays')
      .then((module) => {
        const HolidaysCtor = module.default as new (country: string) => HolidayProvider
        return new HolidaysCtor('KR')
      })
      .catch(() => null)
  }
  return koreanHolidayProviderPromise
}

async function getKoreanHolidaySet(monthText: string): Promise<Set<string>> {
  if (holidayMonthCache.has(monthText)) {
    return holidayMonthCache.get(monthText) ?? new Set<string>()
  }

  const [yearStr, monthStr] = monthText.split('-')
  const year = Number(yearStr)
  const month = Number(monthStr)
  const holidaySet = new Set<string>()
  const provider = await loadKoreanHolidayProvider()
  if (!provider) {
    holidayMonthCache.set(monthText, holidaySet)
    return holidaySet
  }

  const holidays = provider.getHolidays(year)
  holidays.forEach((holiday) => {
    if (holiday.type !== 'public') return
    const ymd = extractHolidayDate(holiday)
    if (!ymd) return

    const [y, m] = ymd.split('-').map(Number)
    if (y === year && m === month) {
      holidaySet.add(ymd)
    }
  })
  holidayMonthCache.set(monthText, holidaySet)
  return holidaySet
}

function extractHolidayDate(holiday: HolidayRecord): string | null {
  if (typeof holiday.date === 'string' && /^\d{4}-\d{2}-\d{2}/.test(holiday.date)) {
    return holiday.date.slice(0, 10)
  }
  if (holiday.start instanceof Date && !Number.isNaN(holiday.start.getTime())) {
    const y = holiday.start.getFullYear()
    const m = String(holiday.start.getMonth() + 1).padStart(2, '0')
    const d = String(holiday.start.getDate()).padStart(2, '0')
    return `${y}-${m}-${d}`
  }
  return null
}

function tabTitle(tab: TabKey): string {
  switch (tab) {
    case 'chat':
      return '채팅'
    case 'photos':
      return '사진'
    case 'calendar':
      return '일정'
    case 'info':
      return '정보'
    case 'more':
      return '설정'
  }
}

function bindEvents(): void {
  const familySelect = document.querySelector<HTMLSelectElement>('#familySelect')
  familySelect?.addEventListener('change', async (e) => {
    const target = e.target as HTMLSelectElement
    state.selectedFamilyId = target.value
    state.selectedRoomId = null
    state.infoSelectedItemId = null
    state.chatRoomHeaderExpanded = false
    state.chatMediaActionsExpanded = false
    await loadAllForCurrentTab()
  })

  bindActionEvents(appRoot)

  const photoUploadInput = document.querySelector<HTMLInputElement>('#photoUploadInput')
  photoUploadInput?.addEventListener('change', async () => {
    if (!photoUploadInput.files || photoUploadInput.files.length === 0 || !state.selectedFamilyId) {
      return
    }

    const form = new FormData()
    Array.from(photoUploadInput.files).forEach((file) => form.append('files', file))
    form.append('targetFamilyIds', state.selectedFamilyId)

    const uploaded = await safe(() => apiFetch<Photo[]>('/photos/upload', { method: 'POST', body: form }, true))
    if (!uploaded) return
    toast(`${uploaded.length}개 업로드 완료`)
    await loadPhotos(true, false)
    photoUploadInput.value = ''
  })

  if (state.activeTab === 'photos') {
    bindPhotosInfiniteScroll()
  }

  const infoSearchInput = document.querySelector<HTMLInputElement>('#infoSearchInput')
  infoSearchInput?.addEventListener('input', () => {
    state.infoSearchKeyword = infoSearchInput.value
    refreshInfoArea()
  })

  const messageInput = document.querySelector<HTMLInputElement>('#messageInput')
  messageInput?.addEventListener('keydown', (event) => {
    if (event.key !== 'Enter') return
    if (event.isComposing) return
    event.preventDefault()
    void sendTextMessage()
  })

  const sendChatMedia = async (file: File): Promise<void> => {
    if (!state.selectedRoomId) return
    const form = new FormData()
    form.append('file', file)

    const sent = await safe(() =>
      apiFetch<Message>(`/rooms/${state.selectedRoomId}/messages/photo`, { method: 'POST', body: form }, true),
    )
    if (!sent) return
    toast('사진을 채팅으로 보냈습니다.')
    await loadRoomMessages(false)
    render()
    keepChatPinnedToLatest()
  }

  const bindChatMediaInput = (selector: string): void => {
    const input = document.querySelector<HTMLInputElement>(selector)
    input?.addEventListener('click', () => {
      input.value = ''
    })
    input?.addEventListener('change', async () => {
      if (!input.files || input.files.length === 0 || !state.selectedRoomId) {
        return
      }
      const file = input.files[0]
      input.value = ''
      if (!file) return
      await sendChatMedia(file)
    })
  }

  bindChatMediaInput('#chatPhotoInput')
}

function bindActionEvents(root: ParentNode): void {
  root.querySelectorAll<HTMLElement>('[data-action]').forEach((el) => {
    el.addEventListener('click', async () => {
      const action = el.dataset.action
      if (!action) return

      await handleAction(action, el)
    })
  })
}

async function handleAction(action: string, el: HTMLElement): Promise<void> {
  switch (action) {
    case 'tab': {
      const tab = el.dataset.tab as TabKey
      state.activeTab = tab
      state.selectedRoomId = null
      state.chatRoomHeaderExpanded = false
      state.chatMediaActionsExpanded = false
      await loadAllForCurrentTab()
      return
    }
    case 'create-room':
      openCreateRoomModal()
      return
    case 'submit-create-room':
      await submitCreateRoomFromModal()
      return
    case 'open-room': {
      const roomId = el.dataset.roomId
      if (!roomId) return
      state.selectedRoomId = roomId
      state.selectedRoomName = el.dataset.roomName ?? '대화방'
      state.chatRoomHeaderExpanded = false
      state.chatMediaActionsExpanded = false
      await loadRoomMessages(false)
      render()
      keepChatPinnedToLatest()
      startRoomMessagePolling()
      return
    }
    case 'toggle-chat-media':
      state.chatMediaActionsExpanded = !state.chatMediaActionsExpanded
      render()
      keepChatPinnedToLatest()
      return
    case 'toggle-room-header':
      state.chatRoomHeaderExpanded = !state.chatRoomHeaderExpanded
      render()
      keepChatPinnedToLatest()
      return
    case 'rename-room':
      await renameCurrentRoom()
      return
    case 'leave-room':
      await leaveCurrentRoom()
      return
    case 'open-add-room-members':
      await openAddRoomMembersModal()
      return
    case 'submit-add-room-members':
      await submitAddRoomMembersFromModal()
      return
    case 'back-room-list':
      state.selectedRoomId = null
      state.chatRoomHeaderExpanded = false
      state.chatMediaActionsExpanded = false
      stopRoomMessagePolling()
      await loadRooms(false)
      render()
      return
    case 'delete-room':
      await deleteCurrentRoom()
      return
    case 'send-text':
      await sendTextMessage()
      return
    case 'send-location':
      await sendLocationMessage()
      return
    case 'open-photo':
      openPhotoModal(
        el.dataset.original ?? '',
        el.dataset.photoId ?? '',
        el.dataset.allowDelete !== '0',
        el.dataset.allowAddAlbum === '1',
        el.dataset.mediaType === 'VIDEO' ? 'VIDEO' : 'PHOTO',
        el.dataset.uploaderName ?? '',
        el.dataset.createdAt ?? '',
      )
      return
    case 'add-photo-to-album': {
      const photoId = el.dataset.photoId
      if (!photoId) return
      await addPhotoToAlbum(photoId)
      return
    }
    case 'delete-photo-modal': {
      const photoId = el.dataset.photoId
      if (!photoId) return
      if (!window.confirm('사진을 삭제할까요?')) return
      await safe(() => apiFetch<void>(`/photos/${photoId}`, { method: 'DELETE' }))
      closeModal()
      await loadPhotos(true, false)
      return
    }
    case 'close-modal':
      closeModal()
      return
    case 'prev-month':
      shiftMonth(-1)
      await loadCalendar()
      return
    case 'next-month':
      shiftMonth(1)
      await loadCalendar()
      return
    case 'select-date': {
      const date = el.dataset.date
      if (!date) return
      state.selectedDate = date
      await loadCalendar()
      return
    }
    case 'add-schedule':
      await addSchedule()
      return
    case 'submit-schedule-create':
      await submitCreateScheduleFromModal()
      return
    case 'edit-schedule': {
      const seriesId = el.dataset.seriesId
      if (!seriesId) return
      await editSchedule(seriesId)
      return
    }
    case 'submit-schedule-edit': {
      const seriesId = el.dataset.seriesId
      if (!seriesId) return
      await submitEditScheduleFromModal(seriesId)
      return
    }
    case 'delete-schedule': {
      const seriesId = el.dataset.seriesId
      if (!seriesId) return
      if (!window.confirm('이 반복 일정을 삭제하면 시리즈 전체가 삭제됩니다.')) return
      await safe(() => apiFetch<void>(`/schedules/series/${seriesId}`, { method: 'DELETE' }))
      await loadCalendar()
      return
    }
    case 'open-add-info-modal':
      openAddInfoModal()
      return
    case 'submit-add-info':
      await submitAddInfoFromModal()
      return
    case 'open-info-item': {
      const itemId = el.dataset.itemId
      if (!itemId) return
      state.infoSelectedItemId = state.infoSelectedItemId === itemId ? null : itemId
      refreshInfoArea()
      return
    }
    case 'close-info-detail':
      state.infoSelectedItemId = null
      refreshInfoArea()
      return
    case 'add-info':
      await addInfo()
      return
    case 'edit-info': {
      const itemId = el.dataset.itemId
      if (!itemId) return
      await editInfo(itemId)
      return
    }
    case 'toggle-pin': {
      const itemId = el.dataset.itemId
      if (!itemId || !state.selectedFamilyId) return
      const pinned = el.dataset.pinned === '1'
      await safe(() =>
        apiFetch<FamilyInfoItem>(`/families/${state.selectedFamilyId}/info/${itemId}/pin`, {
          method: 'POST',
          body: JSON.stringify({ pinned: !pinned }),
        }),
      )
      await loadInfoItems()
      return
    }
    case 'delete-info': {
      const itemId = el.dataset.itemId
      if (!itemId || !state.selectedFamilyId) return
      if (!window.confirm('항목을 삭제할까요?')) return
      await safe(() => apiFetch<void>(`/families/${state.selectedFamilyId}/info/${itemId}`, { method: 'DELETE' }))
      if (state.infoSelectedItemId === itemId) {
        state.infoSelectedItemId = null
      }
      await loadInfoItems()
      return
    }
    case 'logout':
      await safe(() => apiFetch<void>('/auth/logout', { method: 'POST' }))
      state.me = null
      stopPollers()
      render()
      return
    case 'create-family':
      await createFamily()
      return
    case 'delete-family': {
      const familyId = el.dataset.familyId
      if (!familyId) return
      if (!window.confirm('Family를 삭제할까요? 관련 데이터가 함께 정리됩니다.')) return
      await safe(() => apiFetch<void>(`/admin/families/${familyId}`, { method: 'DELETE' }))
      await loadAdminData()
      return
    }
    case 'create-user':
      await createUser()
      return
    case 'submit-create-user':
      await submitCreateUserFromModal()
      return
    case 'edit-user': {
      const userId = el.dataset.userId
      if (!userId) return
      await openEditUserModal(userId)
      return
    }
    case 'submit-edit-user': {
      const userId = el.dataset.userId
      if (!userId) return
      await submitEditUserFromModal(userId)
      return
    }
    default:
      return
  }
}

async function bootstrap(): Promise<void> {
  const me = await safe(() => apiFetch<MeResponse>('/me'))
  if (!me) {
    state.me = null
    render()
    return
  }

  state.me = me
  state.selectedFamilyId = me.families[0]?.familyId ?? null
  state.activeTab = 'chat'
  state.selectedRoomId = null
  await loadAllForCurrentTab()
  startBadgePolling()
  startRoomListPolling()
}

async function loadAllForCurrentTab(): Promise<void> {
  if (!state.selectedFamilyId || !state.me) {
    render()
    return
  }

  await loadMembers()

  if (state.activeTab === 'chat') {
    await loadRooms()
    await markSeen('CHAT')
  }
  if (state.activeTab === 'photos') {
    await loadPhotos(true, false)
    await markSeen('PHOTOS')
  }
  if (state.activeTab === 'calendar') {
    await loadCalendar()
    await markSeen('CALENDAR')
  }
  if (state.activeTab === 'info') {
    await loadInfoItems()
    await markSeen('INFO')
  }
  if (state.activeTab === 'more' && state.me.role === 'ADMIN') {
    await loadAdminData()
  }

  await loadBadges(false)
  render()
}

async function loadMembers(): Promise<void> {
  if (!state.selectedFamilyId) return
  const members = await safe(() => apiFetch<MemberSummary[]>(`/families/${state.selectedFamilyId}/members`))
  if (!members) return
  state.members = members
}

async function loadRooms(shouldRender = false): Promise<boolean> {
  if (!state.selectedFamilyId) return false
  const rooms = await safe(() => apiFetch<RoomSummary[]>(`/families/${state.selectedFamilyId}/rooms`))
  if (!rooms) return false
  const changed = JSON.stringify(state.rooms) !== JSON.stringify(rooms)
  state.rooms = rooms
  if (shouldRender && changed) {
    render()
  }
  return changed
}

async function loadRoomMessages(shouldRender = true): Promise<boolean> {
  if (!state.selectedRoomId) return false
  const messages = await safe(() => apiFetch<Message[]>(`/rooms/${state.selectedRoomId}/messages?limit=50`))
  if (!messages) return false
  const changed = JSON.stringify(state.messages) !== JSON.stringify(messages)
  state.messages = messages
  if (shouldRender && changed) {
    render()
  }
  return changed
}

async function loadPhotos(reset = true, shouldRender = true): Promise<boolean> {
  if (!state.selectedFamilyId) return false
  if (state.photosLoading) return false
  if (!reset && !state.photosHasMore) return false

  if (reset) {
    state.photos = []
    state.photosCursor = null
    state.photosHasMore = true
  }

  const params = new URLSearchParams()
  params.set('limit', String(PHOTO_PAGE_SIZE))
  if (!reset && state.photosCursor) {
    params.set('cursor', state.photosCursor)
  }

  state.photosLoading = true
  if (!shouldRender) {
    refreshPhotosArea()
  }
  const photos = await safe(() => apiFetch<Photo[]>(`/families/${state.selectedFamilyId}/photos?${params.toString()}`))
  state.photosLoading = false
  if (!photos) {
    if (shouldRender) {
      render()
    } else {
      refreshPhotosArea()
    }
    return false
  }

  if (reset) {
    state.photos = photos
  } else {
    state.photos = [...state.photos, ...photos]
  }
  state.photosHasMore = photos.length === PHOTO_PAGE_SIZE
  if (photos.length > 0) {
    state.photosCursor = photos[photos.length - 1].createdAt
  }

  if (shouldRender) {
    render()
  } else {
    refreshPhotosArea()
  }
  return photos.length > 0
}

async function loadCalendar(): Promise<void> {
  if (!state.selectedFamilyId) return
  const data = await safe(() =>
    apiFetch<CalendarResponse>(
      `/families/${state.selectedFamilyId}/calendar?month=${state.selectedMonth}&day=${state.selectedDate}`,
    ),
  )
  if (!data) return
  state.calendar = data
  state.calendarHolidayDates = await getKoreanHolidaySet(state.selectedMonth)
  render()
}

async function loadInfoItems(): Promise<void> {
  if (!state.selectedFamilyId) return
  const items = await safe(() => apiFetch<FamilyInfoItem[]>(`/families/${state.selectedFamilyId}/info`))
  if (!items) return
  state.infoItems = items
  if (state.infoSelectedItemId && !state.infoItems.some((item) => item.itemId === state.infoSelectedItemId)) {
    state.infoSelectedItemId = null
  }
  render()
}

async function loadAdminData(): Promise<void> {
  if (!state.me || state.me.role !== 'ADMIN') return

  const families = await safe(() => apiFetch<AdminFamily[]>('/admin/families'))
  if (families) {
    state.adminFamilies = families
  }
  const users = await safe(() => apiFetch<AdminUser[]>('/admin/users'))
  if (users) {
    state.adminUsers = users
  }
  render()
}

async function loadBadges(shouldRender = true): Promise<boolean> {
  if (!state.selectedFamilyId) return false
  const badges = await safe(() => apiFetch<BadgeResponse>(`/families/${state.selectedFamilyId}/badges`))
  if (!badges) return false
  const changed = JSON.stringify(state.badges) !== JSON.stringify(badges)
  state.badges = badges
  if (shouldRender && changed) {
    render()
  }
  return changed
}

async function markSeen(scope: SeenScope): Promise<void> {
  if (!state.selectedFamilyId) return
  await safe(() =>
    apiFetch<void>(`/families/${state.selectedFamilyId}/seen`, {
      method: 'POST',
      body: JSON.stringify({ scope }),
    }),
  )
}

function openCreateRoomModal(): void {
  const modal = document.querySelector<HTMLDivElement>('#modal')
  if (!modal || !state.me) return

  const memberCheckboxes = state.members
    .map((member) => {
      const displayName = member.nickname || member.name
      const isMe = member.userId === state.me?.userId

      return `
        <label class="checkbox-item">
          <input
            class="create-room-member"
            type="checkbox"
            value="${member.userId}"
            ${isMe ? 'checked disabled' : ''}
          />
          <span>${escapeHtml(displayName)}${isMe ? ' (나)' : ''}</span>
        </label>
      `
    })
    .join('')

  modal.innerHTML = `
    <div class="modal-card">
      <div class="modal-head">
        <div style="font-weight:1000">채팅방 만들기</div>
        <button class="btn" data-action="close-modal">닫기</button>
      </div>
      <div class="modal-body">
        <div class="stack" style="width:100%">
          <div class="field">
            <label>방 이름(선택)</label>
            <input id="createRoomNameInput" placeholder="예: 가족방" />
          </div>
          <div class="field">
            <label>초대할 가족 구성원 선택</label>
            <div class="family-grid">
              ${memberCheckboxes || '<div class="empty">가족 구성원이 없습니다.</div>'}
            </div>
            <div class="small" style="margin-top:8px">현재 로그인한 사용자는 자동으로 포함됩니다.</div>
          </div>
          <button class="btn primary full" data-action="submit-create-room">방 생성</button>
        </div>
      </div>
    </div>
  `
  modal.classList.add('open')
  bindModalActionEvents(modal)

  const roomNameInput = document.querySelector<HTMLInputElement>('#createRoomNameInput')
  roomNameInput?.focus()
}

async function openAddRoomMembersModal(): Promise<void> {
  if (!state.selectedRoomId || !state.me) return

  const roomMembers = await safe(() => apiFetch<string[]>(`/rooms/${state.selectedRoomId}/members`))
  if (!roomMembers) return

  const roomMemberSet = new Set(roomMembers)
  const candidateMembers = state.members.filter((member) => !roomMemberSet.has(member.userId))

  const modal = document.querySelector<HTMLDivElement>('#modal')
  if (!modal) return

  const memberCheckboxes = candidateMembers
    .map((member) => {
      const displayName = member.nickname || member.name
      return `
        <label class="checkbox-item">
          <input class="add-room-member" type="checkbox" value="${member.userId}" />
          <span>${escapeHtml(displayName)}</span>
        </label>
      `
    })
    .join('')

  modal.innerHTML = `
    <div class="modal-card">
      <div class="modal-head">
        <div style="font-weight:1000">가족 추가</div>
        <button class="btn" data-action="close-modal">닫기</button>
      </div>
      <div class="modal-body">
        <div class="stack" style="width:100%">
          <div class="field">
            <label>대화방에 추가할 가족 선택</label>
            <div class="family-grid">
              ${memberCheckboxes || '<div class="empty">추가 가능한 가족이 없습니다.</div>'}
            </div>
          </div>
          <button class="btn primary full" data-action="submit-add-room-members" ${candidateMembers.length === 0 ? 'disabled' : ''}>가족 추가</button>
        </div>
      </div>
    </div>
  `
  modal.classList.add('open')
  bindModalActionEvents(modal)
}

async function submitAddRoomMembersFromModal(): Promise<void> {
  if (!state.selectedRoomId) return

  const memberUserIds = Array.from(document.querySelectorAll<HTMLInputElement>('.add-room-member:checked')).map(
    (el) => el.value,
  )
  if (memberUserIds.length === 0) {
    toast('추가할 가족을 1명 이상 선택하세요.', true)
    return
  }

  const added = await safe(() =>
    apiFetch<Message>(`/rooms/${state.selectedRoomId}/members`, {
      method: 'POST',
      body: JSON.stringify({ memberUserIds }),
    }),
  )
  if (!added) return

  closeModal()
  toast('가족을 추가했습니다.')
  await loadRooms(false)
  await loadRoomMessages(false)
  render()
  keepChatPinnedToLatest()
}

async function submitCreateRoomFromModal(): Promise<void> {
  if (!state.selectedFamilyId) return

  const roomName = (document.querySelector<HTMLInputElement>('#createRoomNameInput')?.value ?? '').trim()
  const memberUserIds = Array.from(document.querySelectorAll<HTMLInputElement>('.create-room-member:checked'))
    .filter((el) => !el.disabled)
    .map((el) => el.value)

  if (memberUserIds.length === 0) {
    toast('초대할 가족을 1명 이상 선택하세요.', true)
    return
  }

  const created = await safe(() =>
    apiFetch<RoomSummary>(`/families/${state.selectedFamilyId}/rooms`, {
      method: 'POST',
      body: JSON.stringify({ roomName, memberUserIds }),
    }),
  )
  if (!created) return

  closeModal()
  toast('방이 생성되었습니다.')
  await loadRooms()
  render()
}

async function deleteCurrentRoom(): Promise<void> {
  if (!state.selectedRoomId) return
  if (!window.confirm('방을 삭제할까요?')) return

  await safe(() => apiFetch<void>(`/rooms/${state.selectedRoomId}`, { method: 'DELETE' }))
  state.selectedRoomId = null
  state.chatRoomHeaderExpanded = false
  state.chatMediaActionsExpanded = false
  state.messages = []
  await loadRooms()
  render()
}

async function leaveCurrentRoom(): Promise<void> {
  if (!state.selectedRoomId) return
  if (!window.confirm('채팅방에서 나갈까요?')) return

  const roomId = state.selectedRoomId
  const left = await safe(() => apiFetch<void>(`/rooms/${roomId}/members/me`, { method: 'DELETE' }))
  if (left === null) return

  state.selectedRoomId = null
  state.selectedRoomName = ''
  state.chatRoomHeaderExpanded = false
  state.chatMediaActionsExpanded = false
  state.messages = []
  stopRoomMessagePolling()
  await loadRooms(false)
  render()
  toast('채팅방에서 나갔습니다.')
}

async function renameCurrentRoom(): Promise<void> {
  if (!state.selectedRoomId) return

  const nextRoomName = window.prompt('새 방 제목', state.selectedRoomName)?.trim() ?? ''
  if (!nextRoomName) return

  const updated = await safe(() =>
    apiFetch<RoomSummary>(`/rooms/${state.selectedRoomId}/name`, {
      method: 'PUT',
      body: JSON.stringify({ roomName: nextRoomName }),
    }),
  )
  if (!updated) return

  state.selectedRoomName = updated.roomName
  await loadRooms(false)
  render()
  keepChatPinnedToLatest()
  toast('방 제목이 변경되었습니다.')
}

async function addPhotoToAlbum(photoId: string): Promise<void> {
  if (!state.selectedFamilyId) return

  const added = await safe(() =>
    apiFetch<Photo>(`/families/${state.selectedFamilyId}/photos/${photoId}/add`, {
      method: 'POST',
    }),
  )
  if (!added) return

  state.messages = state.messages.map((message) =>
    message.attachmentPhotoId === photoId ? { ...message, photoInAlbum: true } : message,
  )
  if (!state.photos.some((photo) => photo.photoId === added.photoId)) {
    state.photos = [added, ...state.photos]
  }

  closeModal()
  refreshChatMessageArea()
  toast('앨범에 추가했습니다.')
}

async function sendTextMessage(): Promise<void> {
  if (!state.selectedRoomId) return
  const input = document.querySelector<HTMLInputElement>('#messageInput')
  const text = (input?.value ?? '').trim()
  if (!text) return

  const sent = await safe(() =>
    apiFetch<Message>(`/rooms/${state.selectedRoomId}/messages`, {
      method: 'POST',
      body: JSON.stringify({ type: 'TEXT', text }),
    }),
  )
  if (!sent) return

  if (input) input.value = ''
  await loadRoomMessages(false)
  render()
  keepChatPinnedToLatest()
}

async function sendLocationMessage(): Promise<void> {
  if (!state.selectedRoomId) return
  const parseManualLocation = (): { lat: number; lng: number } | null => {
    const locationInput = window.prompt('위도,경도를 입력하세요 (예: 37.5665,126.9780)', '37.5665,126.9780')?.trim() ?? ''
    if (!locationInput) return null

    const normalized = locationInput.replace(/\s+/g, '')
    const [latPart, lngPart] = normalized.split(',')
    const lat = Number(latPart)
    const lng = Number(lngPart)
    if (Number.isNaN(lat) || Number.isNaN(lng)) {
      toast('좌표 형식이 올바르지 않습니다. 예: 37.5665,126.9780', true)
      return null
    }
    return { lat, lng }
  }

  const sendCoordinates = async (lat: number, lng: number): Promise<void> => {
    const sent = await safe(() =>
      apiFetch<Message>(`/rooms/${state.selectedRoomId}/messages`, {
        method: 'POST',
        body: JSON.stringify({ type: 'LOCATION', locationLat: lat, locationLng: lng }),
      }),
    )
    if (!sent) return

    toast('위치를 전송했습니다.')
    await loadRoomMessages(false)
    render()
    keepChatPinnedToLatest()
  }

  const isLocalhost = window.location.hostname === 'localhost' || window.location.hostname === '127.0.0.1'
  const canUseGeolocation = navigator.geolocation && (window.isSecureContext || isLocalhost)

  if (canUseGeolocation) {
    toast('현재 위치를 확인 중입니다...')
    const position = await new Promise<GeolocationPosition | null>((resolve) => {
      navigator.geolocation.getCurrentPosition(
        (value) => resolve(value),
        () => resolve(null),
        {
          enableHighAccuracy: true,
          timeout: 10000,
          maximumAge: 0,
        },
      )
    })

    if (position) {
      const lat = Number(position.coords.latitude.toFixed(7))
      const lng = Number(position.coords.longitude.toFixed(7))
      if (!Number.isNaN(lat) && !Number.isNaN(lng)) {
        await sendCoordinates(lat, lng)
        return
      }
    }

    toast('현재 위치를 가져오지 못해 수동 입력으로 전환합니다.', true)
  } else {
    toast('자동 위치를 사용할 수 없어 수동 입력으로 전환합니다.', true)
  }

  const manualCoordinates = parseManualLocation()
  if (!manualCoordinates) return
  await sendCoordinates(manualCoordinates.lat, manualCoordinates.lng)
}

async function addSchedule(): Promise<void> {
  if (!state.selectedFamilyId) return
  openScheduleModal('create')
}

async function editSchedule(seriesId: string): Promise<void> {
  const series = await safe(() => apiFetch<ScheduleSeriesResponse>(`/schedules/series/${seriesId}`))
  if (!series) return

  openScheduleModal('edit', series)
}

function openScheduleModal(mode: 'create' | 'edit', series?: ScheduleSeriesResponse): void {
  const modal = document.querySelector<HTMLDivElement>('#modal')
  if (!modal) return

  if (mode === 'create') {
    const repeatOptions = (['NONE', 'WEEKLY', 'MONTHLY', 'YEARLY'] as RepeatType[])
      .map((value) => `<option value="${value}" ${value === 'NONE' ? 'selected' : ''}>${repeatTypeLabel(value)}</option>`)
      .join('')

    modal.innerHTML = `
      <div class="modal-card">
        <div class="modal-head">
          <div style="font-weight:1000">일정 등록</div>
          <button class="btn" data-action="close-modal">닫기</button>
        </div>
        <div class="modal-body">
          <div class="stack" style="width:100%; padding:14px">
            <div class="field">
              <label>일정 내용</label>
              <input id="scheduleTitleInput" maxlength="160" placeholder="예: 병원 방문" />
            </div>
            <div class="field">
              <label>시작 날짜</label>
              <input id="scheduleStartDateInput" type="date" value="${escapeHtml(state.selectedDate)}" />
            </div>
            <div class="field">
              <label>반복</label>
              <select id="scheduleRepeatTypeInput">${repeatOptions}</select>
            </div>
            <button class="btn primary full" data-action="submit-schedule-create">일정 등록</button>
          </div>
        </div>
      </div>
    `
    modal.classList.add('open')
    bindModalActionEvents(modal)
    document.querySelector<HTMLInputElement>('#scheduleTitleInput')?.focus()
    return
  }

  const title = series?.title ?? ''
  const startDate = series?.startDate ?? state.selectedDate
  const repeatType = series?.repeatType ?? 'NONE'

  const repeatOptions = (['NONE', 'WEEKLY', 'MONTHLY', 'YEARLY'] as RepeatType[])
    .map((value) => `<option value="${value}" ${repeatType === value ? 'selected' : ''}>${repeatTypeLabel(value)}</option>`)
    .join('')

  modal.innerHTML = `
    <div class="modal-card">
      <div class="modal-head">
        <div style="font-weight:1000">일정 수정</div>
        <button class="btn" data-action="close-modal">닫기</button>
      </div>
      <div class="modal-body">
        <div class="stack" style="width:100%; padding:14px">
          <div class="field">
            <label>일정 내용</label>
            <input id="scheduleTitleInput" value="${escapeHtml(title)}" maxlength="160" placeholder="예: 병원 방문" />
          </div>
          <div class="field">
            <label>시작 날짜</label>
            <input id="scheduleStartDateInput" type="date" value="${escapeHtml(startDate)}" />
          </div>
          <div class="field">
            <label>반복</label>
            <select id="scheduleRepeatTypeInput">${repeatOptions}</select>
          </div>
          <button class="btn primary full" data-action="submit-schedule-edit" data-series-id="${series?.seriesId ?? ''}">일정 수정</button>
        </div>
      </div>
    </div>
  `
  modal.classList.add('open')
  bindModalActionEvents(modal)
  document.querySelector<HTMLInputElement>('#scheduleTitleInput')?.focus()
}

function repeatTypeLabel(repeatType: RepeatType): string {
  switch (repeatType) {
    case 'NONE':
      return '반복 없음'
    case 'WEEKLY':
      return '매주'
    case 'MONTHLY':
      return '매월'
    case 'YEARLY':
      return '매년'
  }
}

function readScheduleCreateFormValues():
  | {
      title: string
      startDate: string
      repeatType: RepeatType
    }
  | null {
  const title = (document.querySelector<HTMLInputElement>('#scheduleTitleInput')?.value ?? '').trim()
  const startDate = (document.querySelector<HTMLInputElement>('#scheduleStartDateInput')?.value ?? '').trim()
  const repeatType = (document.querySelector<HTMLSelectElement>('#scheduleRepeatTypeInput')?.value ?? 'NONE') as RepeatType

  if (!title) {
    toast('일정 내용을 입력하세요.', true)
    return null
  }
  if (!startDate) {
    toast('시작 날짜를 선택하세요.', true)
    return null
  }
  const allowedRepeat: RepeatType[] = ['NONE', 'WEEKLY', 'MONTHLY', 'YEARLY']
  if (!allowedRepeat.includes(repeatType)) {
    toast('반복 타입이 올바르지 않습니다.', true)
    return null
  }

  return {
    title,
    startDate,
    repeatType,
  }
}

function readScheduleEditFormValues():
  | {
      title: string
      startDate: string
      repeatType: RepeatType
    }
  | null {
  const title = (document.querySelector<HTMLInputElement>('#scheduleTitleInput')?.value ?? '').trim()
  const startDate = (document.querySelector<HTMLInputElement>('#scheduleStartDateInput')?.value ?? '').trim()
  const repeatType = (document.querySelector<HTMLSelectElement>('#scheduleRepeatTypeInput')?.value ?? 'NONE') as RepeatType

  if (!title) {
    toast('일정 내용을 입력하세요.', true)
    return null
  }
  if (!startDate) {
    toast('시작 날짜를 선택하세요.', true)
    return null
  }
  const allowedRepeat: RepeatType[] = ['NONE', 'WEEKLY', 'MONTHLY', 'YEARLY']
  if (!allowedRepeat.includes(repeatType)) {
    toast('반복 타입이 올바르지 않습니다.', true)
    return null
  }

  return {
    title,
    startDate,
    repeatType,
  }
}

async function submitCreateScheduleFromModal(): Promise<void> {
  if (!state.selectedFamilyId) return

  const payload = readScheduleCreateFormValues()
  if (!payload) return

  const created = await safe(() =>
    apiFetch<ScheduleSeriesResponse>('/schedules/series', {
      method: 'POST',
      body: JSON.stringify({
        title: payload.title,
        startDate: payload.startDate,
        time: null,
        repeatType: payload.repeatType,
        responsibleUserId: null,
        note: null,
        familyIds: [state.selectedFamilyId],
      }),
    }),
  )
  if (!created) return

  closeModal()
  state.selectedMonth = payload.startDate.slice(0, 7)
  state.selectedDate = payload.startDate
  toast('일정을 등록했습니다.')
  await loadCalendar()
}

async function submitEditScheduleFromModal(seriesId: string): Promise<void> {
  if (!state.selectedFamilyId) return
  const payload = readScheduleEditFormValues()
  if (!payload) return
  if (!window.confirm('이 반복 일정을 수정하면 시리즈 전체에 적용됩니다.')) return

  const updated = await safe(() =>
    apiFetch<ScheduleSeriesResponse>(`/schedules/series/${seriesId}`, {
      method: 'PUT',
      body: JSON.stringify({
        title: payload.title,
        startDate: payload.startDate,
        time: null,
        repeatType: payload.repeatType,
        responsibleUserId: null,
        note: null,
        familyIds: [state.selectedFamilyId],
      }),
    }),
  )
  if (!updated) return

  closeModal()
  state.selectedMonth = payload.startDate.slice(0, 7)
  state.selectedDate = payload.startDate
  toast('일정을 수정했습니다.')
  await loadCalendar()
}

async function addInfo(): Promise<void> {
  openAddInfoModal()
}

function openAddInfoModal(): void {
  const modal = document.querySelector<HTMLDivElement>('#modal')
  if (!modal) return

  modal.innerHTML = `
    <div class="modal-card">
      <div class="modal-head">
        <div style="font-weight:1000">정보 등록</div>
        <button class="btn" data-action="close-modal">닫기</button>
      </div>
      <div class="modal-body">
        <div class="stack info-add-form" style="width:100%; padding:14px">
          <div class="field">
            <label>제목</label>
            <div class="info-add-title-row">
              <input class="info-add-title-input" id="addInfoTitleInput" maxlength="140" placeholder="예: 병원 연락처" />
              <label class="info-pin-toggle" for="addInfoPinnedInput">
                <span>📌 고정</span>
                <input id="addInfoPinnedInput" type="checkbox" />
              </label>
            </div>
          </div>
          <div class="field">
            <label>내용</label>
            <textarea id="addInfoValueInput" placeholder="등록할 내용을 입력하세요"></textarea>
          </div>
          <button class="btn primary full" data-action="submit-add-info">등록</button>
        </div>
      </div>
    </div>
  `
  modal.classList.add('open')
  bindModalActionEvents(modal)
  document.querySelector<HTMLInputElement>('#addInfoTitleInput')?.focus()
}

async function submitAddInfoFromModal(): Promise<void> {
  if (!state.selectedFamilyId) return

  const title = (document.querySelector<HTMLInputElement>('#addInfoTitleInput')?.value ?? '').trim()
  const value = (document.querySelector<HTMLTextAreaElement>('#addInfoValueInput')?.value ?? '').trim()
  const pinned = document.querySelector<HTMLInputElement>('#addInfoPinnedInput')?.checked ?? false

  if (!title) {
    toast('제목을 입력하세요.', true)
    return
  }
  if (!value) {
    toast('내용을 입력하세요.', true)
    return
  }

  const created = await safe(() =>
    apiFetch<FamilyInfoItem>(`/families/${state.selectedFamilyId}/info`, {
      method: 'POST',
      body: JSON.stringify({ title, value, pinned, sortOrder: 0 }),
    }),
  )
  if (!created) return

  closeModal()
  toast('정보를 등록했습니다.')
  await loadInfoItems()
}

async function editInfo(itemId: string): Promise<void> {
  if (!state.selectedFamilyId) return
  const existing = state.infoItems.find((i) => i.itemId === itemId)
  if (!existing) return

  const title = window.prompt('항목 제목', existing.title)?.trim() ?? ''
  if (!title) return
  const value = window.prompt('항목 내용', existing.value)?.trim() ?? ''
  if (!value) return

  await safe(() =>
    apiFetch<FamilyInfoItem>(`/families/${state.selectedFamilyId}/info/${itemId}`, {
      method: 'PUT',
      body: JSON.stringify({
        title,
        value,
        pinned: existing.pinned,
        sortOrder: existing.sortOrder,
      }),
    }),
  )

  await loadInfoItems()
}

async function createFamily(): Promise<void> {
  const name = window.prompt('Family 이름', '')?.trim() ?? ''
  if (!name) return

  await safe(() =>
    apiFetch<AdminFamily>('/admin/families', {
      method: 'POST',
      body: JSON.stringify({ name }),
    }),
  )

  await loadAdminData()
  await bootstrap()
}

async function createUser(): Promise<void> {
  openCreateUserModal()
}

function openCreateUserModal(): void {
  const modal = document.querySelector<HTMLDivElement>('#modal')
  if (!modal) return

  if (state.adminFamilies.length === 0) {
    toast('먼저 Family를 생성하세요.', true)
    return
  }

  const familyCheckboxes = state.adminFamilies
    .map((family) => {
      const checked = family.familyId === state.selectedFamilyId ? 'checked' : ''
      return `
        <label class="checkbox-item">
          <input class="create-user-family" type="checkbox" value="${family.familyId}" ${checked} />
          <span>${escapeHtml(family.name)}</span>
        </label>
      `
    })
    .join('')

  modal.innerHTML = `
    <div class="modal-card">
      <div class="modal-head">
        <div style="font-weight:1000">사용자 추가</div>
        <button class="btn" data-action="close-modal">닫기</button>
      </div>
      <div class="modal-body">
        <div class="stack" style="width:100%; padding:14px">
          <div class="field">
            <label>이름</label>
            <input id="createUserNameInput" placeholder="예: 홍길동" />
          </div>
          <div class="field">
            <label>전화번호</label>
            <input id="createUserPhoneInput" placeholder="예: 010-1234-5678" />
          </div>
          <div class="field">
            <label>애칭</label>
            <input id="createUserNicknameInput" placeholder="예: 길동" />
          </div>
          <div class="field">
            <label>대표 색상</label>
            <input id="createUserColorInput" type="color" value="#3b82f6" />
          </div>
          <div class="field">
            <label>가족 선택</label>
            <div class="family-grid">
              ${familyCheckboxes}
            </div>
          </div>
          <button class="btn primary full" data-action="submit-create-user">사용자 생성</button>
        </div>
      </div>
    </div>
  `
  modal.classList.add('open')
  bindModalActionEvents(modal)

  const phoneInput = document.querySelector<HTMLInputElement>('#createUserPhoneInput')
  bindPhoneAutoFormat(phoneInput)
  document.querySelector<HTMLInputElement>('#createUserNameInput')?.focus()
}

async function submitCreateUserFromModal(): Promise<void> {
  const name = (document.querySelector<HTMLInputElement>('#createUserNameInput')?.value ?? '').trim()
  const phoneInput = document.querySelector<HTMLInputElement>('#createUserPhoneInput')
  const phone = formatPhoneNumber(phoneInput?.value ?? '')
  const nicknameInput = document.querySelector<HTMLInputElement>('#createUserNicknameInput')
  let nickname = (nicknameInput?.value ?? '').trim()
  const colorHex = (document.querySelector<HTMLInputElement>('#createUserColorInput')?.value ?? '#3b82f6').toLowerCase()
  const familyIds = Array.from(document.querySelectorAll<HTMLInputElement>('.create-user-family:checked')).map(
    (el) => el.value,
  )

  if (phoneInput) {
    phoneInput.value = phone
  }
  if (!nickname) {
    nickname = name
    if (nicknameInput) {
      nicknameInput.value = nickname
    }
  }

  if (!name || !phone || !nickname) {
    toast('이름/전화번호/애칭을 입력하세요.', true)
    return
  }
  if (familyIds.length === 0) {
    toast('가족을 1개 이상 선택하세요.', true)
    return
  }

  const created = await safe(() =>
    apiFetch<AdminUser>('/admin/users', {
      method: 'POST',
      body: JSON.stringify({ name, phone, nickname, colorHex, familyIds }),
    }),
  )
  if (!created) return

  closeModal()
  toast('사용자가 생성되었습니다.')
  await loadAdminData()
}

async function openEditUserModal(userId: string): Promise<void> {
  const targetUser = state.adminUsers.find((u) => u.userId === userId)
  if (!targetUser) {
    toast('사용자를 찾을 수 없습니다.', true)
    return
  }

  if (state.adminFamilies.length === 0) {
    toast('Family가 없습니다. 먼저 Family를 생성하세요.', true)
    return
  }

  const assigned = await safe(() => apiFetch<UserFamiliesResponse>(`/admin/users/${userId}/families`))
  if (!assigned) return

  const defaultColor = getMemberColorHex(userId)
  const assignedSet = new Set(assigned.familyIds)
  const familyCheckboxes = state.adminFamilies
    .map(
      (family) => `
        <label class="checkbox-item">
          <input
            class="edit-user-family-checkbox"
            type="checkbox"
            value="${family.familyId}"
            ${assignedSet.has(family.familyId) ? 'checked' : ''}
          />
          <span>${escapeHtml(family.name)}</span>
        </label>
      `,
    )
    .join('')

  const modal = document.querySelector<HTMLDivElement>('#modal')
  if (!modal) return

  modal.innerHTML = `
    <div class="modal-card">
      <div class="modal-head">
        <div style="font-weight:1000">사용자 수정</div>
        <button class="btn" data-action="close-modal">닫기</button>
      </div>
      <div class="modal-body">
        <div class="stack" style="width:100%; padding:14px">
          <div class="field">
            <label>이름</label>
            <input id="editUserNameInput" value="${escapeHtml(targetUser.name)}" />
          </div>
          <div class="field">
            <label>전화번호</label>
            <input id="editUserPhoneInput" value="${escapeHtml(targetUser.phone)}" />
          </div>
          <div class="field">
            <label>애칭</label>
            <input id="editUserNicknameInput" value="${escapeHtml(targetUser.nickname)}" />
          </div>
          <div class="field">
            <label>대표 색상</label>
            <input id="editUserColorInput" type="color" value="${escapeHtml(defaultColor)}" />
          </div>
          <div class="field">
            <label>가족 선택</label>
            <div class="family-grid">
              ${familyCheckboxes}
            </div>
          </div>
          <button class="btn primary full" data-action="submit-edit-user" data-user-id="${userId}">수정 저장</button>
        </div>
      </div>
    </div>
  `
  modal.classList.add('open')
  bindModalActionEvents(modal)

  const phoneInput = document.querySelector<HTMLInputElement>('#editUserPhoneInput')
  bindPhoneAutoFormat(phoneInput)
  document.querySelector<HTMLInputElement>('#editUserNameInput')?.focus()
}

async function submitEditUserFromModal(userId: string): Promise<void> {
  const name = (document.querySelector<HTMLInputElement>('#editUserNameInput')?.value ?? '').trim()
  const phoneInput = document.querySelector<HTMLInputElement>('#editUserPhoneInput')
  const phone = formatPhoneNumber(phoneInput?.value ?? '')
  const nickname = (document.querySelector<HTMLInputElement>('#editUserNicknameInput')?.value ?? '').trim()
  const colorHex = (document.querySelector<HTMLInputElement>('#editUserColorInput')?.value ?? '#3b82f6').toLowerCase()
  const familyIds = Array.from(document.querySelectorAll<HTMLInputElement>('.edit-user-family-checkbox:checked')).map(
    (el) => el.value,
  )

  if (phoneInput) {
    phoneInput.value = phone
  }

  if (!name || !phone || !nickname) {
    toast('이름/전화번호/애칭을 입력하세요.', true)
    return
  }
  if (familyIds.length === 0) {
    toast('가족을 1개 이상 선택하세요.', true)
    return
  }

  const updated = await safe(() =>
    apiFetch<AdminUser>(`/admin/users/${userId}`, {
      method: 'PUT',
      body: JSON.stringify({ name, phone, nickname, colorHex, familyIds }),
    }),
  )
  if (!updated) return

  closeModal()
  toast('사용자 정보가 수정되었습니다.')
  await loadAdminData()

  if (state.me && state.me.userId === userId) {
    state.me = { ...state.me, name: updated.name, phone: updated.phone, nickname: updated.nickname }
    render()
  }
}

function openPhotoModal(
  originalUrl: string,
  photoId: string,
  allowDelete = true,
  allowAddAlbum = false,
  mediaType: MediaType = 'PHOTO',
  uploaderName = '',
  createdAt = '',
): void {
  const modal = document.querySelector<HTMLDivElement>('#modal')
  if (!modal) return

  const deleteButton = allowDelete && photoId
    ? `<button class="btn danger tiny" data-action="delete-photo-modal" data-photo-id="${photoId}">삭제</button>`
    : ''
  const addToAlbumButton = allowAddAlbum && photoId
    ? `<button class="btn primary tiny" data-action="add-photo-to-album" data-photo-id="${photoId}">앨범에 추가</button>`
    : ''

  const mediaBody =
    mediaType === 'VIDEO'
      ? `<video src="${escapeHtml(originalUrl)}" controls playsinline preload="metadata"></video>`
      : `<img src="${escapeHtml(originalUrl)}" alt="photo" />`
  const metaLabel = formatPhotoMetaLabel(uploaderName, createdAt)

  modal.innerHTML = `
    <div class="modal-card">
      <div class="modal-head">
        <div class="modal-head-meta">${escapeHtml(metaLabel)}</div>
        <div class="row" style="gap:8px">
          ${addToAlbumButton}
          ${deleteButton}
          <button class="btn tiny" data-action="close-modal">닫기</button>
        </div>
      </div>
      <div class="modal-body">
        ${mediaBody}
      </div>
    </div>
  `
  modal.classList.add('open')
  bindModalActionEvents(modal)
}

function bindModalActionEvents(modal: HTMLDivElement): void {
  modal.querySelectorAll<HTMLElement>('[data-action]').forEach((el) => {
    el.addEventListener('click', async () => handleAction(el.dataset.action ?? '', el))
  })
  modal.onclick = (e) => {
    if (e.target === modal) {
      closeModal()
    }
  }
}

function closeModal(): void {
  const modal = document.querySelector<HTMLDivElement>('#modal')
  if (!modal) return
  modal.classList.remove('open')
  modal.innerHTML = ''
}

function refreshChatRoomListArea(): void {
  if (state.activeTab !== 'chat' || state.selectedRoomId) return

  const list = document.querySelector<HTMLDivElement>('#chatRoomList')
  if (!list) {
    render()
    return
  }

  list.innerHTML = renderChatRoomItemsHtml()
  bindActionEvents(list)
}

function refreshChatMessageArea(forceScrollToBottom = false): void {
  if (state.activeTab !== 'chat' || !state.selectedRoomId) return

  const list = document.querySelector<HTMLDivElement>('#chatMessageList')
  if (!list) {
    render()
    if (forceScrollToBottom) {
      keepChatPinnedToLatest()
    }
    return
  }

  const shouldScroll = forceScrollToBottom || isNearBottom(list)
  list.innerHTML = renderChatMessagesHtml()
  bindActionEvents(list)
  bindChatMediaLoadEvents(shouldScroll)
  if (shouldScroll) {
    keepChatPinnedToLatest()
  }
}

function refreshPhotosArea(): void {
  if (state.activeTab !== 'photos') return

  const gallery = document.querySelector<HTMLDivElement>('#photoGallery')
  const status = document.querySelector<HTMLDivElement>('#photosLoadStatus')
  if (!gallery || !status) return

  gallery.innerHTML = renderPhotoGalleryItemsHtml()
  status.innerHTML = renderPhotosLoadStatusHtml()
  bindActionEvents(gallery)
}

function refreshInfoArea(): void {
  if (state.activeTab !== 'info') return

  const list = document.querySelector<HTMLDivElement>('#infoList')
  if (!list) {
    render()
    return
  }

  const { ordered } = getFilteredInfoItems()
  list.innerHTML = renderInfoTitleListHtml(ordered, state.infoSelectedItemId) || '<div class="empty">등록된 정보가 없습니다.</div>'

  bindActionEvents(list)
}

function bindPhotosInfiniteScroll(): void {
  const main = document.querySelector<HTMLElement>('#mainContent')
  if (!main) return

  const maybeLoadMore = async (): Promise<void> => {
    if (state.activeTab !== 'photos' || state.photosLoading || !state.photosHasMore) {
      return
    }
    const remaining = main.scrollHeight - main.scrollTop - main.clientHeight
    if (remaining > 220) return

    const loaded = await loadPhotos(false, false)
    if (!loaded) return

    // If the viewport is still not filled, continue loading next page.
    const remainingAfter = main.scrollHeight - main.scrollTop - main.clientHeight
    if (remainingAfter <= 220) {
      await maybeLoadMore()
    }
  }

  main.addEventListener('scroll', () => {
    void maybeLoadMore()
  })
  void maybeLoadMore()
}

function isNearBottom(container: HTMLElement): boolean {
  const threshold = 72
  const distance = container.scrollHeight - container.scrollTop - container.clientHeight
  return distance <= threshold
}

function scrollChatToBottom(force = false): void {
  if (state.activeTab !== 'chat' || !state.selectedRoomId) return
  const list = document.querySelector<HTMLDivElement>('#chatMessageList')
  if (!list) return

  if (force || isNearBottom(list)) {
    list.scrollTop = list.scrollHeight
  }
}

function keepChatPinnedToLatest(): void {
  if (state.activeTab !== 'chat' || !state.selectedRoomId) return

  const pinToBottom = () => scrollChatToBottom(true)
  bindChatMediaLoadEvents(true)

  window.requestAnimationFrame(() => {
    pinToBottom()
    window.requestAnimationFrame(pinToBottom)
  })
  window.setTimeout(pinToBottom, 80)
  window.setTimeout(pinToBottom, 220)
}

function bindChatMediaLoadEvents(keepPinned: boolean): void {
  const list = document.querySelector<HTMLDivElement>('#chatMessageList')
  if (!list) return

  list.querySelectorAll<HTMLImageElement>('img.chat-photo-thumb').forEach((img) => {
    if (img.dataset.pinBound === '1') return
    img.dataset.pinBound = '1'

    const onLoad = () => {
      if (keepPinned) {
        scrollChatToBottom(true)
      }
    }

    if (img.complete) {
      onLoad()
      return
    }

    img.addEventListener('load', onLoad, { once: true })
    img.addEventListener('error', onLoad, { once: true })
  })

  list.querySelectorAll<HTMLVideoElement>('video.chat-video-thumb').forEach((video) => {
    if (video.dataset.pinBound === '1') return
    video.dataset.pinBound = '1'

    const onLoad = () => {
      if (keepPinned) {
        scrollChatToBottom(true)
      }
    }

    if (video.readyState >= 1) {
      onLoad()
      return
    }

    video.addEventListener('loadeddata', onLoad, { once: true })
    video.addEventListener('loadedmetadata', onLoad, { once: true })
    video.addEventListener('error', onLoad, { once: true })
  })
}

function refreshBottomBadgeArea(): void {
  const tabBadgeMap: Record<TabKey, boolean> = {
    chat: state.badges.chatNew,
    photos: state.badges.photosNew,
    calendar: state.badges.calendarNew,
    info: state.badges.infoNew,
    more: false,
  }

  document.querySelectorAll<HTMLButtonElement>('.navbtn[data-tab]').forEach((button) => {
    const tab = button.dataset.tab as TabKey
    if (!tab) return
    const show = tabBadgeMap[tab]
    const existingPill = button.querySelector<HTMLDivElement>('.pill')

    if (show && !existingPill) {
      const pill = document.createElement('div')
      pill.className = 'pill'
      pill.textContent = 'NEW'
      button.appendChild(pill)
    }
    if (!show && existingPill) {
      existingPill.remove()
    }
  })
}

function startRoomListPolling(): void {
  if (roomsPoller !== null) window.clearInterval(roomsPoller)
  roomsPoller = window.setInterval(async () => {
    if (state.me && state.activeTab === 'chat' && !state.selectedRoomId) {
      const changed = await loadRooms(false)
      if (changed) {
        refreshChatRoomListArea()
      }
    }
  }, 20000)
}

function startRoomMessagePolling(): void {
  if (roomMessagesPoller !== null) window.clearInterval(roomMessagesPoller)
  roomMessagesPoller = window.setInterval(async () => {
    if (state.me && state.activeTab === 'chat' && state.selectedRoomId) {
      const changed = await loadRoomMessages(false)
      if (changed) {
        refreshChatMessageArea()
      }
    }
  }, 4000)
}

function stopRoomMessagePolling(): void {
  if (roomMessagesPoller !== null) {
    window.clearInterval(roomMessagesPoller)
    roomMessagesPoller = null
  }
}

function startBadgePolling(): void {
  if (badgePoller !== null) window.clearInterval(badgePoller)
  badgePoller = window.setInterval(async () => {
    if (state.me && state.selectedFamilyId) {
      const changed = await loadBadges(false)
      if (changed) {
        refreshBottomBadgeArea()
      }
    }
  }, 15000)
}

function stopPollers(): void {
  if (roomsPoller !== null) window.clearInterval(roomsPoller)
  if (roomMessagesPoller !== null) window.clearInterval(roomMessagesPoller)
  if (badgePoller !== null) window.clearInterval(badgePoller)
  roomsPoller = null
  roomMessagesPoller = null
  badgePoller = null
}

function shiftMonth(diff: number): void {
  const [y, m] = state.selectedMonth.split('-').map(Number)
  const date = new Date(y, m - 1 + diff, 1)
  state.selectedMonth = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`
}

function formatMonthTitle(month: string): string {
  const [y, m] = month.split('-')
  return `${y}년 ${Number(m)}월`
}

function formatTime(value: string): string {
  const d = new Date(value)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

function formatDateShort(value: string): string {
  const d = new Date(value)
  const month = d.getMonth() + 1
  const date = d.getDate()
  return `${month}/${date}`
}

function formatDateTime(value: string): string {
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return value
  const year = d.getFullYear()
  const month = String(d.getMonth() + 1).padStart(2, '0')
  const date = String(d.getDate()).padStart(2, '0')
  const hour = String(d.getHours()).padStart(2, '0')
  const minute = String(d.getMinutes()).padStart(2, '0')
  return `${year}-${month}-${date} ${hour}:${minute}`
}

function formatPhotoMetaLabel(uploaderName: string, createdAt: string): string {
  const dateText = createdAt ? formatDateTime(createdAt) : ''
  const nameText = uploaderName.trim()
  if (nameText && dateText) return `[${nameText}] ${dateText}`
  if (nameText) return `[${nameText}]`
  if (dateText) return dateText
  return ''
}

function bindPhoneAutoFormat(input: HTMLInputElement | null): void {
  if (!input) return

  const applyFormat = (): void => {
    input.value = formatPhoneNumber(input.value)
  }

  input.addEventListener('input', applyFormat)
  input.addEventListener('blur', applyFormat)
  applyFormat()
}

function formatPhoneNumber(rawValue: string): string {
  const digits = rawValue.replace(/\D/g, '')
  if (!digits) return ''

  if (digits.startsWith('02')) {
    const limited = digits.slice(0, 10)
    if (limited.length <= 2) return limited
    if (limited.length <= 5) return `${limited.slice(0, 2)}-${limited.slice(2)}`
    if (limited.length <= 9) return `${limited.slice(0, 2)}-${limited.slice(2, 5)}-${limited.slice(5)}`
    return `${limited.slice(0, 2)}-${limited.slice(2, 6)}-${limited.slice(6)}`
  }

  const limited = digits.slice(0, 11)
  if (limited.startsWith('1') && limited.length <= 8) {
    if (limited.length <= 4) return limited
    return `${limited.slice(0, 4)}-${limited.slice(4)}`
  }

  if (limited.length <= 3) return limited
  if (limited.length <= 7) return `${limited.slice(0, 3)}-${limited.slice(3)}`
  if (limited.length <= 10) return `${limited.slice(0, 3)}-${limited.slice(3, 6)}-${limited.slice(6)}`
  return `${limited.slice(0, 3)}-${limited.slice(3, 7)}-${limited.slice(7)}`
}

function escapeHtml(value: string): string {
  return value
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;')
}

void bootstrap()
