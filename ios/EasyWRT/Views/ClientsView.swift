import SwiftUI

struct ClientsView: View {
    @Environment(\.palette) private var p
    let clients: [ClientInfo]
    @State private var query = ""

    private var filtered: [ClientInfo] {
        let q = query.trimmingCharacters(in: .whitespaces).lowercased()
        guard !q.isEmpty else { return clients }
        return clients.filter {
            $0.name.lowercased().contains(q) || $0.ip.contains(q) || $0.mac.lowercased().contains(q)
        }
    }

    var body: some View {
        VStack(spacing: 10) {
            HStack {
                Image(systemName: "magnifyingglass").foregroundColor(p.text3)
                TextField("Search clients…", text: $query)
                    .foregroundColor(p.text1)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
            }
            .padding(10)
            .background(p.surface)
            .cornerRadius(12)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(p.border, lineWidth: 0.8))
            .padding(.horizontal, 16)
            .padding(.top, 10)

            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(filtered) { client in
                        HStack(spacing: 12) {
                            ZStack {
                                RoundedRectangle(cornerRadius: 10)
                                    .fill(p.blue.opacity(0.12))
                                    .frame(width: 36, height: 36)
                                Image(systemName: client.wireless ? "wifi" : "cable.connector")
                                    .foregroundColor(p.blue)
                                    .font(.system(size: 15))
                            }
                            VStack(alignment: .leading, spacing: 2) {
                                Text(client.name).font(.subheadline.weight(.medium)).foregroundColor(p.text1)
                                Text("\(client.ip) · \(client.mac)")
                                    .font(.caption2).foregroundColor(p.text3)
                            }
                            Spacer()
                            Circle().fill(p.green).frame(width: 7, height: 7)
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 10)
                        Divider().background(p.border).padding(.leading, 62)
                    }
                }
                .background(p.surface)
                .cornerRadius(16)
                .overlay(RoundedRectangle(cornerRadius: 16).stroke(p.border, lineWidth: 0.8))
                .padding(.horizontal, 16)
                .padding(.bottom, 16)
            }
        }
        .background(p.bg.ignoresSafeArea())
    }
}
