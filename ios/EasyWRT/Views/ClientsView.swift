import SwiftUI

struct ClientsView: View {
    @Environment(\.palette) private var p
    let clients: [ClientInfo]
    let onWake: (ClientInfo) -> Void
    let onStaticLease: (ClientInfo) -> Void
    let onDisconnect: (ClientInfo) -> Void
    let onBlock: (ClientInfo) -> Void

    @State private var query = ""
    @State private var filter = 0 // 0=All, 1=WiFi, 2=LAN
    @State private var selectedClient: ClientInfo?

    private var filtered: [ClientInfo] {
        let q = query.trimmingCharacters(in: .whitespaces).lowercased()
        return clients.filter { cl in
            let matchFilter = filter == 0 || (filter == 1 && cl.wireless) || (filter == 2 && !cl.wireless)
            let matchQ = q.isEmpty || cl.name.lowercased().contains(q) || cl.ip.contains(q) || cl.mac.lowercased().contains(q)
            return matchFilter && matchQ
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

            Picker("Filter", selection: $filter) {
                Text("All (\(clients.count))").tag(0)
                Text("WiFi (\(clients.filter { $0.wireless }.count))").tag(1)
                Text("LAN (\(clients.filter { !$0.wireless }.count))").tag(2)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 16)

            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(filtered) { client in
                        Button {
                            selectedClient = client
                        } label: {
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
                                if client.wireless && client.signalDbm != 0 {
                                    Text("\(client.signalDbm) dBm")
                                        .font(.caption2.weight(.medium))
                                        .foregroundColor(client.signalDbm >= -60 ? p.green : p.amber)
                                }
                                Circle().fill(p.green).frame(width: 7, height: 7)
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 10)
                        }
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
        .confirmationDialog(
            selectedClient?.name ?? "Client",
            isPresented: Binding(get: { selectedClient != nil }, set: { if !$0 { selectedClient = nil } }),
            titleVisibility: .visible
        ) {
            if let cl = selectedClient {
                Button("Wake-on-LAN") { onWake(cl) }
                Button("Assign Static IP") { onStaticLease(cl) }
                if cl.wireless {
                    Button("Disconnect WiFi") { onDisconnect(cl) }
                }
                Button("Block Device", role: .destructive) { onBlock(cl) }
                Button("Cancel", role: .cancel) {}
            }
        }
    }
}
