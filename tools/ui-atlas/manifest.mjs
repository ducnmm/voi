/**
 * Single source of truth for Voi UI Atlas screens across Web & iOS versions.
 * Each screen maps aligned flows across Web Desktop, Web Mobile, and iOS runtimes.
 */

export const GROUPS = [
  { id: "auth", label: "Auth & Khám phá công khai" },
  { id: "sessions", label: "Kèo & Bản đồ" },
  { id: "session-detail", label: "Chi tiết kèo & Thao tác" },
  { id: "comms", label: "Tin nhắn, Thông báo & Lời mời" },
  { id: "social", label: "Nhóm & Bạn cùng sân" },
  { id: "account", label: "Hồ sơ & Cài đặt" },
];

export const TARGETS = [
  {
    id: "ios-18",
    label: "iOS 18",
    shortLabel: "iOS 18",
    sublabel: "Pre-Liquid Glass",
    kind: "ios",
    iosMajor: 18,
    frame: "phone",
    aspect: 393 / 852,
  },
  {
    id: "ios-26",
    label: "iOS 26",
    shortLabel: "iOS 26",
    sublabel: "Liquid Glass · Standard iPhone",
    kind: "ios",
    iosMajor: 26,
    frame: "phone",
    aspect: 393 / 852,
  },
  {
    id: "ios-27",
    label: "iOS 27",
    shortLabel: "iOS 27",
    sublabel: "Liquid Glass · iOS 27",
    kind: "ios",
    iosMajor: 27,
    frame: "phone",
    aspect: 393 / 852,
  },
];

export const THEMES = [
  { id: "light", label: "Sáng (Light)" },
  { id: "dark", label: "Tối (Dark)" },
];

export const SCREENS = [
  // Group 1: Auth & Onboarding
  {
    id: "onboarding",
    group: "auth",
    title: "Giới thiệu (Onboarding)",
    description: "Màn hình chào mừng lần đầu mở ứng dụng",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/onboarding.tsx",
      ios: "apps/ios/Voi/Screens/OnboardingView.swift",
    },
  },
  {
    id: "login",
    group: "auth",
    title: "Đăng nhập",
    description: "Đăng nhập Google / Apple / Dev",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/login-screen.tsx",
      ios: "apps/ios/Voi/Screens/LoginView.swift",
    },
  },
  {
    id: "discover-public",
    group: "auth",
    title: "Khám phá công khai (Chưa đăng nhập)",
    description: "Feed kèo cộng đồng công khai trên Web",
    web: true,
    ios: false,
    sourceFiles: {
      web: "apps/web/src/components/community-feed.tsx",
    },
  },
  {
    id: "community-detail",
    group: "auth",
    title: "Chi tiết kèo cộng đồng",
    description: "Trang xem kèo cộng đồng & liên hệ chủ kèo",
    web: true,
    ios: false,
    sourceFiles: {
      web: "apps/web/src/components/community-listing-view.tsx",
    },
  },

  // Group 2: Sessions & Map
  {
    id: "home-upcoming",
    group: "sessions",
    title: "Trang chủ — Kèo sắp tới",
    description: "Danh sách kèo sắp diễn ra + tab bar / sidebar",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/sessions-feed.tsx",
      ios: "apps/ios/Voi/Screens/HomeView.swift",
    },
  },
  {
    id: "home-filter",
    group: "sessions",
    title: "Bộ lọc kèo",
    description: "Dialog / Sheet lọc trình độ, sân, còn chỗ, sắp xếp",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/sessions-feed.tsx",
      ios: "apps/ios/Voi/Screens/HomeView.swift",
    },
  },
  {
    id: "home-past",
    group: "sessions",
    title: "Lịch sử kèo đã qua",
    description: "Danh sách các buổi chơi đã kết thúc",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/sessions-feed.tsx",
      ios: "apps/ios/Voi/Screens/HomeView.swift",
    },
  },
  {
    id: "map",
    group: "sessions",
    title: "Bản đồ sân gần đây",
    description: "Xem vị trí sân & danh sách kèo trên bản đồ",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/app/map/page.tsx",
      ios: "apps/ios/Voi/Screens/MapBrowseView.swift",
    },
  },
  {
    id: "session-create",
    group: "sessions",
    title: "Tạo kèo mới",
    description: "Biểu mẫu tạo kèo cầu lông mới",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/session-form.tsx",
      ios: "apps/ios/Voi/Screens/CreateSessionView.swift",
    },
  },

  // Group 3: Session Detail & Actions
  {
    id: "session-detail-host",
    group: "session-detail",
    title: "Chi tiết kèo — Phần trên (Chủ kèo)",
    description: "Thông tin kèo, bản đồ sân, RSVP",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/session-view.tsx",
      ios: "apps/ios/Voi/Screens/SessionDetailView.swift",
    },
  },
  {
    id: "session-detail-host-lower",
    group: "session-detail",
    title: "Chi tiết kèo — Sân, Chi phí & Điểm danh",
    description: "Phần dưới: chia tiền, xếp sân, điểm danh, danh sách chờ",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/session-view.tsx",
      ios: "apps/ios/Voi/Screens/SessionDetailView.swift",
    },
  },
  {
    id: "session-detail-player",
    group: "session-detail",
    title: "Chi tiết kèo (Người chơi)",
    description: "Góc nhìn người chơi đã tham gia + nút thanh toán",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/session-view.tsx",
      ios: "apps/ios/Voi/Screens/SessionDetailView.swift",
    },
  },
  {
    id: "session-edit",
    group: "session-detail",
    title: "Chỉnh sửa thông tin kèo",
    description: "Form sửa kèo dành cho chủ kèo",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/session-form.tsx",
      ios: "apps/ios/Voi/Screens/CreateSessionView.swift",
    },
  },
  {
    id: "session-lineup",
    group: "session-detail",
    title: "Xếp sân (Lineup Board)",
    description: "Màn hình xếp người chơi vào từng sân trên iOS",
    web: false,
    ios: true,
    sourceFiles: {
      ios: "apps/ios/Voi/Screens/LineupBoardView.swift",
    },
  },
  {
    id: "session-payment",
    group: "session-detail",
    title: "Thanh toán & Mã QR",
    description: "Sheet / Dialog hiển thị chi phí và QR thanh toán",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/session-view.tsx",
      ios: "apps/ios/Voi/Screens/PaymentQRView.swift",
    },
  },
  {
    id: "session-share",
    group: "session-detail",
    title: "Chia sẻ mã QR & Link mời",
    description: "Sheet chia sẻ link mời vào kèo",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/share-sheet.tsx",
      ios: "apps/ios/Voi/Screens/InviteShareView.swift",
    },
  },
  {
    id: "session-score",
    group: "session-detail",
    title: "Thêm tỷ số trận đấu",
    description: "Form ghi nhận kết quả trận đấu",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/session-view.tsx",
      ios: "apps/ios/Voi/Screens/AddScoreView.swift",
    },
  },
  {
    id: "session-review",
    group: "session-detail",
    title: "Viết đánh giá người chơi",
    description: "Chấm sao & bình luận bạn cùng sân",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/components/session-view.tsx",
      ios: "apps/ios/Voi/Screens/WriteReviewView.swift",
    },
  },

  // Group 4: Messages, Alerts & Invites
  {
    id: "messages-list",
    group: "comms",
    title: "Danh sách tin nhắn",
    description: "Hộp thư nhóm cầu lông & các kèo",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/app/messages/page.tsx",
      ios: "apps/ios/Voi/Screens/MessagesView.swift",
    },
  },
  {
    id: "chat-room",
    group: "comms",
    title: "Phòng chat nhóm",
    description: "Hội thoại realtime & thanh nhập tin nhắn",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/app/messages/page.tsx",
      ios: "apps/ios/Voi/Screens/ChatView.swift",
    },
  },
  {
    id: "alerts",
    group: "comms",
    title: "Thông báo",
    description: "Nhắc giờ chơi, thay đổi kèo, danh sách chờ",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/app/notifications/page.tsx",
      ios: "apps/ios/Voi/Screens/NotificationsView.swift",
    },
  },
  {
    id: "invite",
    group: "comms",
    title: "Nhận lời mời kèo",
    description: "Màn hình mở link/mã mời tham gia kèo",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/app/invites/[token]/page.tsx",
      ios: "apps/ios/Voi/Screens/InviteView.swift",
    },
  },

  // Group 5: Groups & People
  {
    id: "groups",
    group: "social",
    title: "Danh sách nhóm của tôi",
    description: "Quản lý & tạo nhóm cầu lông trên Web",
    web: true,
    ios: false,
    sourceFiles: {
      web: "apps/web/src/components/dashboard.tsx",
    },
  },
  {
    id: "group-detail",
    group: "social",
    title: "Chi tiết nhóm",
    description: "Kèo của nhóm, link mời & danh sách thành viên",
    web: true,
    ios: false,
    sourceFiles: {
      web: "apps/web/src/app/groups/[groupId]/page.tsx",
    },
  },
  {
    id: "people-hosts",
    group: "social",
    title: "Danh sách Chủ kèo",
    description: "Thư mục người tổ chức kèo",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/app/people/page.tsx",
      ios: "apps/ios/Voi/Screens/PeopleView.swift",
    },
  },
  {
    id: "people-players",
    group: "social",
    title: "Danh sách Người chơi",
    description: "Thư mục bạn cùng sân",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/app/people/page.tsx",
      ios: "apps/ios/Voi/Screens/PeopleView.swift",
    },
  },
  {
    id: "person-detail",
    group: "social",
    title: "Hồ sơ người chơi công khai",
    description: "Thống kê, nút theo dõi & đánh giá người chơi",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/app/people/[userId]/page.tsx",
      ios: "apps/ios/Voi/Screens/PeopleView.swift",
    },
  },

  // Group 6: Profile & Settings
  {
    id: "profile",
    group: "account",
    title: "Hồ sơ cá nhân",
    description: "Thông tin tài khoản, đổi tên, ảnh & lối tắt quản lý",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/app/profile/page.tsx",
      ios: "apps/ios/Voi/Screens/ProfileView.swift",
    },
  },
  {
    id: "manage-events",
    group: "account",
    title: "Kèo tôi tổ chức",
    description: "Danh sách kèo do bạn làm chủ kèo",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/app/sessions/manage/page.tsx",
      ios: "apps/ios/Voi/Screens/ProfileView.swift",
    },
  },
  {
    id: "settings",
    group: "account",
    title: "Cài đặt",
    description: "Thông báo, ngôn ngữ, giao diện Sáng/Tối & tài khoản",
    web: true,
    ios: true,
    sourceFiles: {
      web: "apps/web/src/app/settings/page.tsx",
      ios: "apps/ios/Voi/Screens/SettingsView.swift",
    },
  },
];
