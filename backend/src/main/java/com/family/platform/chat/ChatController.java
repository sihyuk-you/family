package com.family.platform.chat;

import com.family.platform.common.AppException;
import com.family.platform.common.FamilyAccessGuard;
import com.family.platform.photo.Photo;
import com.family.platform.photo.PhotoFamilyMap;
import com.family.platform.photo.PhotoFamilyMapRepository;
import com.family.platform.photo.PhotoRepository;
import com.family.platform.photo.StorageService;
import com.family.platform.security.AuthFacade;
import com.family.platform.users.AppUserRepository;
import com.family.platform.users.UserFamilyLastSeen;
import com.family.platform.users.UserFamilyLastSeenRepository;
import com.family.platform.users.UserFamilyAccessRepository;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class ChatController {

    private final FamilyAccessGuard familyAccessGuard;
    private final AuthFacade authFacade;
    private final RoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final MessageRepository messageRepository;
    private final PhotoRepository photoRepository;
    private final PhotoFamilyMapRepository photoFamilyMapRepository;
    private final StorageService storageService;
    private final AppUserRepository appUserRepository;
    private final UserFamilyLastSeenRepository userFamilyLastSeenRepository;
    private final UserFamilyAccessRepository userFamilyAccessRepository;

    public ChatController(
        FamilyAccessGuard familyAccessGuard,
        AuthFacade authFacade,
        RoomRepository roomRepository,
        RoomMemberRepository roomMemberRepository,
        MessageRepository messageRepository,
        PhotoRepository photoRepository,
        PhotoFamilyMapRepository photoFamilyMapRepository,
        StorageService storageService,
        AppUserRepository appUserRepository,
        UserFamilyLastSeenRepository userFamilyLastSeenRepository,
        UserFamilyAccessRepository userFamilyAccessRepository
    ) {
        this.familyAccessGuard = familyAccessGuard;
        this.authFacade = authFacade;
        this.roomRepository = roomRepository;
        this.roomMemberRepository = roomMemberRepository;
        this.messageRepository = messageRepository;
        this.photoRepository = photoRepository;
        this.photoFamilyMapRepository = photoFamilyMapRepository;
        this.storageService = storageService;
        this.appUserRepository = appUserRepository;
        this.userFamilyLastSeenRepository = userFamilyLastSeenRepository;
        this.userFamilyAccessRepository = userFamilyAccessRepository;
    }

    @GetMapping("/families/{familyId}/rooms")
    public List<RoomSummaryResponse> listRooms(@PathVariable UUID familyId) {
        familyAccessGuard.requireFamilyAccess(familyId);

        UUID userId = authFacade.currentUserId();
        OffsetDateTime seenAt = userFamilyLastSeenRepository.findByIdUserIdAndIdFamilyId(userId, familyId)
            .map(UserFamilyLastSeen::getLastSeenChatAt)
            .orElse(null);

        List<RoomSummaryResponse> result = new ArrayList<>();
        List<RoomMember> memberships = roomMemberRepository.findByIdUserId(userId);
        for (RoomMember membership : memberships) {
            Room room = roomRepository.findById(membership.getId().getRoomId()).orElse(null);
            if (room == null || !room.getFamilyId().equals(familyId)) {
                continue;
            }

            Message last = messageRepository.findTopByRoomIdOrderByIdDesc(room.getId()).orElse(null);
            result.add(toRoomSummary(room, last, seenAt));
        }

        result.sort(Comparator.comparing(RoomSummaryResponse::lastMessageAt).reversed());
        return result;
    }

    @PostMapping("/families/{familyId}/rooms")
    @Transactional
    public RoomSummaryResponse createRoom(
        @PathVariable UUID familyId,
        @Valid @RequestBody CreateRoomRequest request
    ) {
        familyAccessGuard.requireFamilyAccess(familyId);

        UUID currentUserId = authFacade.currentUserId();
        Set<UUID> memberIds = new HashSet<>();
        if (request.memberUserIds() != null) {
            memberIds.addAll(request.memberUserIds());
        }
        memberIds.add(currentUserId);

        if (memberIds.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_MEMBER", "대화방 멤버를 선택해주세요.");
        }

        for (UUID memberId : memberIds) {
            if (!appUserRepository.existsById(memberId)) {
                throw new AppException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "존재하지 않는 사용자입니다.");
            }
            if (!userFamilyAccessRepository.existsByIdUserIdAndIdFamilyId(memberId, familyId)) {
                throw new AppException(HttpStatus.BAD_REQUEST, "NO_FAMILY_ACCESS", "Family 접근 권한이 없는 사용자가 포함되어 있습니다.");
            }
        }

        Room room = new Room();
        room.setFamilyId(familyId);
        room.setOwnerUserId(currentUserId);
        room.setRoomName(resolveRoomName(request.roomName(), memberIds));
        Room saved = roomRepository.save(room);

        for (UUID memberId : memberIds) {
            RoomMember member = new RoomMember();
            member.setId(new RoomMemberId(saved.getId(), memberId));
            roomMemberRepository.save(member);
        }

        return new RoomSummaryResponse(saved.getId(), saved.getRoomName(), "", saved.getCreatedAt(), false);
    }

    @PutMapping("/rooms/{roomId}/name")
    @Transactional
    public RoomSummaryResponse renameRoom(
        @PathVariable UUID roomId,
        @Valid @RequestBody RenameRoomRequest request
    ) {
        Room room = roomRepository.findById(roomId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "채팅방을 찾을 수 없습니다."));
        familyAccessGuard.requireFamilyAccess(room.getFamilyId());

        UUID userId = authFacade.currentUserId();
        if (!roomMemberRepository.existsByIdRoomIdAndIdUserId(roomId, userId)) {
            throw new AppException(HttpStatus.FORBIDDEN, "ROOM_MEMBER_ONLY", "방 멤버만 수정할 수 있습니다.");
        }

        room.setRoomName(request.roomName().trim());
        Room saved = roomRepository.save(room);

        OffsetDateTime seenAt = userFamilyLastSeenRepository.findByIdUserIdAndIdFamilyId(userId, room.getFamilyId())
            .map(UserFamilyLastSeen::getLastSeenChatAt)
            .orElse(null);
        Message last = messageRepository.findTopByRoomIdOrderByIdDesc(saved.getId()).orElse(null);
        return toRoomSummary(saved, last, seenAt);
    }

    @DeleteMapping("/rooms/{roomId}")
    @Transactional
    public ResponseEntity<Void> deleteRoom(@PathVariable UUID roomId) {
        Room room = roomRepository.findById(roomId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "채팅방을 찾을 수 없습니다."));
        familyAccessGuard.requireFamilyAccess(room.getFamilyId());

        if (!room.getOwnerUserId().equals(authFacade.currentUserId())) {
            throw new AppException(HttpStatus.FORBIDDEN, "ROOM_OWNER_ONLY", "방장만 삭제할 수 있습니다.");
        }

        messageRepository.deleteByRoomId(roomId);
        roomMemberRepository.deleteByIdRoomId(roomId);
        roomRepository.delete(room);

        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/rooms/{roomId}/members/me")
    @Transactional
    public ResponseEntity<Void> leaveRoom(@PathVariable UUID roomId) {
        Room room = roomRepository.findById(roomId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "채팅방을 찾을 수 없습니다."));
        familyAccessGuard.requireFamilyAccess(room.getFamilyId());

        UUID currentUserId = authFacade.currentUserId();
        if (!roomMemberRepository.existsByIdRoomIdAndIdUserId(roomId, currentUserId)) {
            throw new AppException(HttpStatus.FORBIDDEN, "ROOM_MEMBER_ONLY", "방 멤버만 나갈 수 있습니다.");
        }

        List<RoomMember> currentMembers = roomMemberRepository.findByIdRoomId(roomId);
        if (currentMembers.size() <= 1) {
            messageRepository.deleteByRoomId(roomId);
            roomMemberRepository.deleteByIdRoomId(roomId);
            roomRepository.delete(room);
            return ResponseEntity.noContent().build();
        }

        roomMemberRepository.deleteById(new RoomMemberId(roomId, currentUserId));

        if (room.getOwnerUserId().equals(currentUserId)) {
            RoomMember nextOwner = currentMembers.stream()
                .filter(member -> !member.getId().getUserId().equals(currentUserId))
                .min(
                    Comparator.comparing(RoomMember::getJoinedAt)
                        .thenComparing(member -> member.getId().getUserId().toString())
                )
                .orElse(null);
            if (nextOwner != null) {
                room.setOwnerUserId(nextOwner.getId().getUserId());
                roomRepository.save(room);
            }
        }

        Message systemMessage = new Message();
        systemMessage.setRoomId(roomId);
        systemMessage.setSenderUserId(currentUserId);
        systemMessage.setType(MessageType.TEXT);
        systemMessage.setTextContent(resolveDisplayName(currentUserId) + "님이 대화방에서 나갔습니다.");
        messageRepository.save(systemMessage);

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/rooms/{roomId}/members")
    public List<UUID> listRoomMembers(@PathVariable UUID roomId) {
        Room room = roomRepository.findById(roomId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "채팅방을 찾을 수 없습니다."));
        familyAccessGuard.requireFamilyAccess(room.getFamilyId());

        UUID userId = authFacade.currentUserId();
        if (!roomMemberRepository.existsByIdRoomIdAndIdUserId(roomId, userId)) {
            throw new AppException(HttpStatus.FORBIDDEN, "ROOM_MEMBER_ONLY", "방 멤버만 조회할 수 있습니다.");
        }

        return roomMemberRepository.findByIdRoomId(roomId).stream()
            .map(RoomMember::getId)
            .map(RoomMemberId::getUserId)
            .toList();
    }

    @PostMapping("/rooms/{roomId}/members")
    @Transactional
    public MessageResponse addRoomMembers(
        @PathVariable UUID roomId,
        @Valid @RequestBody AddRoomMembersRequest request
    ) {
        Room room = roomRepository.findById(roomId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "채팅방을 찾을 수 없습니다."));
        familyAccessGuard.requireFamilyAccess(room.getFamilyId());

        UUID currentUserId = authFacade.currentUserId();
        if (!roomMemberRepository.existsByIdRoomIdAndIdUserId(roomId, currentUserId)) {
            throw new AppException(HttpStatus.FORBIDDEN, "ROOM_MEMBER_ONLY", "방 멤버만 수정할 수 있습니다.");
        }

        Set<UUID> requestMemberIds = new LinkedHashSet<>();
        if (request.memberUserIds() != null) {
            request.memberUserIds().stream()
                .filter(Objects::nonNull)
                .forEach(requestMemberIds::add);
        }
        requestMemberIds.remove(currentUserId);
        if (requestMemberIds.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_MEMBER", "추가할 가족을 선택해주세요.");
        }

        List<UUID> addedMemberIds = new ArrayList<>();
        for (UUID memberId : requestMemberIds) {
            if (!appUserRepository.existsById(memberId)) {
                throw new AppException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "존재하지 않는 사용자입니다.");
            }
            if (!userFamilyAccessRepository.existsByIdUserIdAndIdFamilyId(memberId, room.getFamilyId())) {
                throw new AppException(HttpStatus.BAD_REQUEST, "NO_FAMILY_ACCESS", "Family 멤버만 추가할 수 있습니다.");
            }
            if (roomMemberRepository.existsByIdRoomIdAndIdUserId(roomId, memberId)) {
                continue;
            }

            RoomMember member = new RoomMember();
            member.setId(new RoomMemberId(roomId, memberId));
            roomMemberRepository.save(member);
            addedMemberIds.add(memberId);
        }

        if (addedMemberIds.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "NO_MEMBER_ADDED", "이미 모두 참여 중인 가족입니다.");
        }

        Message systemMessage = new Message();
        systemMessage.setRoomId(roomId);
        systemMessage.setSenderUserId(currentUserId);
        systemMessage.setType(MessageType.TEXT);
        systemMessage.setTextContent(formatAddedMembersText(addedMemberIds));

        Message saved = messageRepository.save(systemMessage);
        return toResponse(saved, null, false);
    }

    @GetMapping("/rooms/{roomId}/messages")
    public List<MessageResponse> getMessages(
        @PathVariable UUID roomId,
        @RequestParam(required = false) Long afterId,
        @RequestParam(defaultValue = "50") int limit
    ) {
        Room room = roomRepository.findById(roomId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "채팅방을 찾을 수 없습니다."));
        familyAccessGuard.requireFamilyAccess(room.getFamilyId());

        UUID userId = authFacade.currentUserId();
        if (!roomMemberRepository.existsByIdRoomIdAndIdUserId(roomId, userId)) {
            throw new AppException(HttpStatus.FORBIDDEN, "ROOM_MEMBER_ONLY", "방 멤버만 조회할 수 있습니다.");
        }

        List<Message> messages;
        if (afterId != null) {
            messages = messageRepository.findByRoomIdAndIdGreaterThanOrderByIdAsc(roomId, afterId);
        } else {
            messages = new ArrayList<>(messageRepository.findTop50ByRoomIdOrderByIdDesc(roomId));
            messages.sort(Comparator.comparing(Message::getId));
        }

        List<Message> limitedMessages = messages.stream()
            .limit(Math.max(1, Math.min(limit, 200)))
            .toList();
        Map<UUID, Photo> attachedPhotosById = resolveAttachedPhotos(limitedMessages);
        Set<UUID> albumPhotoIds = resolveAlbumPhotoIds(room.getFamilyId(), attachedPhotosById.keySet());

        return limitedMessages.stream()
            .map(message -> {
                UUID attachedPhotoId = message.getAttachmentPhotoId();
                boolean photoInAlbum = attachedPhotoId != null && albumPhotoIds.contains(attachedPhotoId);
                Photo attachedPhoto = attachedPhotoId == null ? null : attachedPhotosById.get(attachedPhotoId);
                return toResponse(message, attachedPhoto, photoInAlbum);
            })
            .toList();
    }

    @PostMapping("/rooms/{roomId}/messages")
    @Transactional
    public MessageResponse sendMessage(
        @PathVariable UUID roomId,
        @Valid @RequestBody SendMessageRequest request
    ) {
        Room room = roomRepository.findById(roomId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "채팅방을 찾을 수 없습니다."));
        familyAccessGuard.requireFamilyAccess(room.getFamilyId());

        UUID userId = authFacade.currentUserId();
        if (!roomMemberRepository.existsByIdRoomIdAndIdUserId(roomId, userId)) {
            throw new AppException(HttpStatus.FORBIDDEN, "ROOM_MEMBER_ONLY", "방 멤버만 전송할 수 있습니다.");
        }

        validateMessagePayload(request);

        Message message = new Message();
        message.setRoomId(roomId);
        message.setSenderUserId(userId);
        message.setType(request.type());
        message.setTextContent(request.text());
        message.setAttachmentPhotoId(request.attachmentPhotoId());
        message.setLocationLat(request.locationLat());
        message.setLocationLng(request.locationLng());

        Message saved = messageRepository.save(message);
        Photo attachedPhoto = null;
        if (saved.getAttachmentPhotoId() != null) {
            attachedPhoto = photoRepository.findById(saved.getAttachmentPhotoId()).orElse(null);
        }
        boolean photoInAlbum = saved.getAttachmentPhotoId() != null
            && photoFamilyMapRepository.existsByIdPhotoIdAndIdFamilyId(saved.getAttachmentPhotoId(), room.getFamilyId());
        return toResponse(saved, attachedPhoto, photoInAlbum);
    }

    @PostMapping("/rooms/{roomId}/messages/photo")
    @Transactional
    public MessageResponse sendPhotoMessage(
        @PathVariable UUID roomId,
        @RequestParam("file") MultipartFile file
    ) {
        Room room = roomRepository.findById(roomId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "채팅방을 찾을 수 없습니다."));
        familyAccessGuard.requireFamilyAccess(room.getFamilyId());

        UUID userId = authFacade.currentUserId();
        if (!roomMemberRepository.existsByIdRoomIdAndIdUserId(roomId, userId)) {
            throw new AppException(HttpStatus.FORBIDDEN, "ROOM_MEMBER_ONLY", "방 멤버만 전송할 수 있습니다.");
        }
        if (file == null || file.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "FILE_REQUIRED", "업로드할 파일이 필요합니다.");
        }

        StorageService.StoredPhoto stored = storageService.savePhoto(file);

        Photo photo = new Photo();
        photo.setUploaderUserId(userId);
        photo.setOriginalPath(stored.originalStoredName());
        photo.setThumbnailPath(stored.thumbnailStoredName());
        photo.setOriginalName(stored.originalName());
        photo.setContentType(stored.contentType());
        photo.setSizeBytes(stored.size());
        Photo savedPhoto = photoRepository.save(photo);

        Message message = new Message();
        message.setRoomId(roomId);
        message.setSenderUserId(userId);
        message.setType(MessageType.PHOTO);
        message.setAttachmentPhotoId(savedPhoto.getId());

        Message savedMessage = messageRepository.save(message);
        return toResponse(savedMessage, savedPhoto, false);
    }

    private String resolveRoomName(String roomName, Set<UUID> memberIds) {
        if (roomName != null && !roomName.isBlank()) {
            return roomName.trim();
        }

        List<String> names = appUserRepository.findAllById(memberIds).stream()
            .map(user -> user.getNickname() == null || user.getNickname().isBlank() ? user.getName() : user.getNickname())
            .sorted()
            .toList();

        if (names.isEmpty()) {
            return "대화방";
        }

        return String.join(" · ", names);
    }

    private void validateMessagePayload(SendMessageRequest request) {
        switch (request.type()) {
            case TEXT -> {
                if (request.text() == null || request.text().isBlank()) {
                    throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_TEXT", "텍스트 메시지를 입력해주세요.");
                }
            }
            case PHOTO -> {
                if (request.attachmentPhotoId() == null) {
                    throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_PHOTO", "사진 ID가 필요합니다.");
                }
                if (!photoRepository.existsById(request.attachmentPhotoId())) {
                    throw new AppException(HttpStatus.BAD_REQUEST, "PHOTO_NOT_FOUND", "존재하지 않는 사진입니다.");
                }
            }
            case VIDEO -> {
                throw new AppException(HttpStatus.BAD_REQUEST, "VIDEO_DISABLED", "동영상 메시지는 현재 지원하지 않습니다.");
            }
            case LOCATION -> {
                if (request.locationLat() == null || request.locationLng() == null) {
                    throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_LOCATION", "위치 좌표가 필요합니다.");
                }
            }
            default -> throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_TYPE", "지원하지 않는 메시지 타입입니다.");
        }
    }

    private Map<UUID, Photo> resolveAttachedPhotos(List<Message> messages) {
        Set<UUID> photoIds = messages.stream()
            .map(Message::getAttachmentPhotoId)
            .filter(Objects::nonNull)
            .collect(java.util.stream.Collectors.toSet());
        if (photoIds.isEmpty()) {
            return Map.of();
        }

        Map<UUID, Photo> photosById = new HashMap<>();
        for (Photo photo : photoRepository.findByIdIn(photoIds)) {
            photosById.put(photo.getId(), photo);
        }
        return photosById;
    }

    private Set<UUID> resolveAlbumPhotoIds(UUID familyId, Set<UUID> candidatePhotoIds) {
        if (candidatePhotoIds.isEmpty()) {
            return Set.of();
        }

        return photoFamilyMapRepository.findByIdFamilyIdAndIdPhotoIdIn(familyId, candidatePhotoIds).stream()
            .map(PhotoFamilyMap::getId)
            .map(id -> id.getPhotoId())
            .collect(java.util.stream.Collectors.toSet());
    }

    private String formatAddedMembersText(List<UUID> memberIds) {
        Map<UUID, String> namesById = new HashMap<>();
        appUserRepository.findAllById(memberIds).forEach(user -> {
            String name = user.getNickname() == null || user.getNickname().isBlank() ? user.getName() : user.getNickname();
            namesById.put(user.getId(), name);
        });

        List<String> labels = memberIds.stream()
            .map(memberId -> namesById.getOrDefault(memberId, "알 수 없음"))
            .map(name -> name + "님")
            .toList();

        if (labels.size() == 1) {
            return labels.get(0) + "을 대화방에 추가했습니다.";
        }
        return String.join(", ", labels) + "을 대화방에 추가했습니다.";
    }

    private String resolveDisplayName(UUID userId) {
        return appUserRepository.findById(userId)
            .map(user -> user.getNickname() == null || user.getNickname().isBlank() ? user.getName() : user.getNickname())
            .orElse("알 수 없음");
    }

    private MessageResponse toResponse(Message message, Photo attachedPhoto, boolean photoInAlbum) {
        String senderName = resolveDisplayName(message.getSenderUserId());

        String photoThumbnailUrl = null;
        String photoOriginalUrl = null;
        if (attachedPhoto != null) {
            photoThumbnailUrl = "/api/v1/public/files/thumb/" + attachedPhoto.getThumbnailPath();
            photoOriginalUrl = "/api/v1/public/files/original/" + attachedPhoto.getOriginalPath();
        }

        return new MessageResponse(
            message.getId(),
            message.getSenderUserId(),
            senderName,
            message.getType(),
            message.getTextContent(),
            message.getAttachmentPhotoId(),
            photoThumbnailUrl,
            photoOriginalUrl,
            photoInAlbum,
            message.getLocationLat(),
            message.getLocationLng(),
            message.getCreatedAt()
        );
    }

    private RoomSummaryResponse toRoomSummary(Room room, Message last, OffsetDateTime seenAt) {
        String preview = last == null ? "" : toPreview(last);
        OffsetDateTime lastAt = last == null ? room.getCreatedAt() : last.getCreatedAt();
        boolean hasNew = seenAt != null && last != null && last.getCreatedAt().isAfter(seenAt);
        return new RoomSummaryResponse(room.getId(), room.getRoomName(), preview, lastAt, hasNew);
    }

    private String toPreview(Message message) {
        return switch (message.getType()) {
            case TEXT -> message.getTextContent() == null ? "" : message.getTextContent();
            case PHOTO -> "[사진]";
            case VIDEO -> "[동영상]";
            case LOCATION -> "[위치 공유]";
        };
    }
}
