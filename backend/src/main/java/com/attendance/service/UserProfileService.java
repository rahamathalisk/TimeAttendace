package com.attendance.service;

import com.attendance.entity.TAAppReg;
import com.attendance.repository.TAAppRegRepository;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Service
public class UserProfileService {
    private static final int MAX_PHOTO_BYTES = 2 * 1024 * 1024;
    private static final int MAX_IMAGE_SIDE = 4096;
    private static final int AVATAR_SIDE = 256;

    private final TAAppRegRepository accounts;
    private final AuthService auth;
    private final JdbcTemplate jdbc;
    private final ManualAudit audit;

    public UserProfileService(TAAppRegRepository accounts, AuthService auth, JdbcTemplate jdbc, ManualAudit audit) {
        this.accounts = accounts;
        this.auth = auth;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public record Details(
            @NotBlank @Size(max = 100) String name,
            @Email @Size(max = 60) String email,
            @Pattern(regexp = "(?:0|[1-9][0-9]{0,9})?") String mobile,
            boolean removePhoto) {}

    public record Profile(String name, String email, String mobile, String photo) {}

    @Transactional(readOnly = true)
    public Profile get(String userId) {
        TAAppReg account = accounts.findByUserId(userId).orElseThrow();
        byte[] photo = jdbc.query("select photo from ta_user_profile_photo where user_id = ?",
                rs -> rs.next() ? rs.getBytes(1) : null, account.getUserId());
        String name = account.getName();
        if (name == null || name.isBlank()) {
            name = auth.getCurrentSession(userId).getName();
        }
        return response(account, name, photo);
    }

    @Transactional
    public Profile update(String userId, Details details, MultipartFile upload) {
        if (upload != null && details.removePhoto()) {
            throw new IllegalArgumentException("Choose either a new photo or removal.");
        }
        Integer mobile = parseMobile(details.mobile());
        byte[] replacement = upload == null ? null : avatar(upload);
        TAAppReg account = accounts.lockByUserId(userId).orElseThrow();
        var previous = contactDetails(account);
        account.setName(details.name().strip());
        account.setEmail(details.email() == null || details.email().isBlank() ? null : details.email());
        account.setMobile(mobile);
        account.setUpdBy(userId.substring(0, Math.min(userId.length(), 30)));
        account.setUpdDt(new Date());
        if (replacement != null) {
            jdbc.update("""
                    insert into ta_user_profile_photo (user_id, photo) values (?, ?)
                    on duplicate key update photo = ?
                    """, account.getUserId(), replacement, replacement);
        } else if (details.removePhoto()) {
            jdbc.update("delete from ta_user_profile_photo where user_id = ?", account.getUserId());
        } else {
            replacement = jdbc.query("select photo from ta_user_profile_photo where user_id = ?",
                    rs -> rs.next() ? rs.getBytes(1) : null, account.getUserId());
        }
        var updated = contactDetails(account);
        if (upload != null) updated.put("photoAction", "UPLOAD");
        if (details.removePhoto()) updated.put("photoAction", "REMOVE");
        audit.record("USER_PROFILE", account.getUserId(), "UPDATE", previous, updated, null);
        return response(account, account.getName(), replacement);
    }

    private Map<String, Object> contactDetails(TAAppReg account) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("name", account.getName());
        values.put("email", account.getEmail());
        values.put("mobile", account.getMobile());
        return values;
    }

    private Profile response(TAAppReg account, String name, byte[] photo) {
        String source = photo == null ? null : "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(photo);
        return new Profile(name, account.getEmail(), account.getMobile() == null ? null : account.getMobile().toString(),
                source);
    }

    private Integer parseMobile(String mobile) {
        if (mobile == null || mobile.isEmpty()) return null;
        try {
            return Integer.valueOf(mobile);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Enter a mobile number up to 2,147,483,647.");
        }
    }

    private byte[] avatar(MultipartFile upload) {
        if (upload.isEmpty() || upload.getSize() > MAX_PHOTO_BYTES) {
            throw new IllegalArgumentException("Choose a JPG or PNG photo up to 2 MB.");
        }
        try (var input = new MemoryCacheImageInputStream(upload.getInputStream())) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException("Choose a valid JPG or PNG photo.");
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.equals("jpeg") && !format.equals("png")) {
                    throw new IllegalArgumentException("Choose a valid JPG or PNG photo.");
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                int longestSide = Math.max(width, height);
                if (longestSide > MAX_IMAGE_SIDE) {
                    throw new IllegalArgumentException("Photo dimensions must be 4096 by 4096 pixels or smaller.");
                }
                // Decode a smaller raster before scaling it to the display size.
                var read = reader.getDefaultReadParam();
                int sampling = Math.max(1, longestSide / (AVATAR_SIDE * 2));
                read.setSourceSubsampling(sampling, sampling, 0, 0);
                var image = reader.read(0, read);
                double scale = Math.min(1.0, (double) AVATAR_SIDE / longestSide);
                var thumbnail = new BufferedImage(Math.max(1, (int) Math.round(width * scale)),
                        Math.max(1, (int) Math.round(height * scale)), BufferedImage.TYPE_INT_RGB);
                var graphics = thumbnail.createGraphics();
                try {
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    graphics.drawImage(image, 0, 0, thumbnail.getWidth(), thumbnail.getHeight(), Color.WHITE, null);
                } finally {
                    graphics.dispose();
                }
                var output = new ByteArrayOutputStream();
                ImageIO.write(thumbnail, "jpeg", output);
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw new IllegalArgumentException("The photo could not be read. Choose another JPG or PNG.");
        }
    }
}
