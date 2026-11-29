import SwiftUI

/// Native in-app legal documents (Privacy Policy & Terms / Community Guidelines)
/// required for App Store compliance (Guidelines 1.2 and 5.1.1).
struct LegalDocumentView: View {
    enum Document: Identifiable {
        case privacy
        case terms

        var id: Self { self }
    }

    let document: Document
    var showsDoneButton: Bool = false
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var languageManager: LanguageManager

    private var isVietnamese: Bool {
        languageManager.language == .vietnamese
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: VoiSpacing.lg) {
                ForEach(sections, id: \.title) { section in
                    VStack(alignment: .leading, spacing: VoiSpacing.sm) {
                        Text(section.title)
                            .font(.headline)
                            .foregroundStyle(VoiColor.ink)
                        Text(section.body)
                            .font(.subheadline)
                            .foregroundStyle(VoiColor.muted)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .voiCard()
                }
            }
            .padding(VoiSpacing.lg)
        }
        .background(VoiColor.background)
        .navigationTitle(title)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .tabBar)
        .toolbar {
            if showsDoneButton {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }

    private var title: LocalizedStringKey {
        switch document {
        case .privacy: "Privacy Policy"
        case .terms: "Terms of Use"
        }
    }

    private struct SectionContent {
        let title: String
        let body: String
    }

    private var sections: [SectionContent] {
        switch (document, isVietnamese) {
        case (.privacy, true):
            [
                SectionContent(
                    title: "Dữ liệu chúng tôi thu thập",
                    body: "Voi chỉ thu thập thông tin cần thiết để vận hành buổi đánh cầu lông: tên hiển thị, địa chỉ email từ Đăng nhập bằng Apple hoặc Google, ảnh đại diện bạn tải lên, lịch sử tham gia kèo, đánh giá, tin nhắn nhóm và mã thông báo đẩy của thiết bị."
                ),
                SectionContent(
                    title: "Mục đích sử dụng",
                    body: "Dữ liệu của bạn được dùng để đồng bộ lịch chơi, quản lý danh sách sân, gửi nhắc lịch và hỗ trợ liên lạc giữa người chơi. Voi không bán dữ liệu cá nhân và không theo dõi bạn trên các ứng dụng hay trang web của bên thứ ba."
                ),
                SectionContent(
                    title: "Quyền kiểm soát và xóa tài khoản",
                    body: "Bạn có thể chỉnh sửa hồ sơ bất cứ lúc nào hoặc xóa vĩnh viễn tài khoản cùng toàn bộ dữ liệu liên quan trực tiếp tại Cài đặt → Xóa tài khoản."
                ),
            ]
        case (.privacy, false):
            [
                SectionContent(
                    title: "Data we collect",
                    body: "Voi collects only what is needed to organize badminton sessions: your display name, email from Sign in with Apple or Google, uploaded photos, RSVPs, reviews, chat messages, and push notification device token."
                ),
                SectionContent(
                    title: "How we use your data",
                    body: "Your information is used solely to coordinate sessions, send reminders, and enable group communication. Voi never sells your personal data and does not track you across third-party apps or websites."
                ),
                SectionContent(
                    title: "Your control & account deletion",
                    body: "You can edit your profile at any time or permanently delete your account and associated data directly in Settings → Delete account."
                ),
            ]
        case (.terms, true):
            [
                SectionContent(
                    title: "Nguyên tắc cộng đồng",
                    body: "Voi dành cho cộng đồng cầu lông văn minh. Nghiêm cấm đăng tải nội dung xúc phạm, quấy rối, spam, lừa đảo hoặc hình ảnh không phù hợp trong tin nhắn, đánh giá và mô tả buổi tập."
                ),
                SectionContent(
                    title: "Báo cáo và chặn người dùng",
                    body: "Bạn có thể nhấn giữ bất kỳ tin nhắn hoặc đánh giá nào, hoặc mở menu trên trang cá nhân để Báo cáo nội dung vi phạm hoặc Chặn người dùng ngay lập tức. Nội dung bị báo cáo và người dùng bị chặn sẽ được ẩn khỏi màn hình của bạn ngay lập tức."
                ),
                SectionContent(
                    title: "Chi phí sân và thanh toán",
                    body: "Voi chỉ hỗ trợ tính chia tiền sân/cầu tham khảo giữa người chơi và chủ sân. Việc thanh toán diễn ra trực tiếp giữa các thành viên ngoài ứng dụng."
                ),
            ]
        case (.terms, false):
            [
                SectionContent(
                    title: "Community guidelines",
                    body: "Voi is built for respectful badminton communities. Harassment, hate speech, spam, fraud, or objectionable content in chats, reviews, or session listings is strictly prohibited and may result in account removal."
                ),
                SectionContent(
                    title: "Reporting & blocking",
                    body: "You can press and hold any chat message or review, or open the menu on a player's profile, to report objectionable content or block a user. Reported items and blocked users are hidden from your feed immediately."
                ),
                SectionContent(
                    title: "Session fees",
                    body: "Voi provides cost-splitting estimates for hosts and players. Payments are settled directly between participants outside the app."
                ),
            ]
        }
    }
}
