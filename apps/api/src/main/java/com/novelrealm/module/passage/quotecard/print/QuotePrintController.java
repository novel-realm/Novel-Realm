package com.novelrealm.module.passage.quotecard.print;

import java.io.IOException;
import java.util.Map;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import jakarta.servlet.ServletException;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import com.novelrealm.module.passage.quotecard.print.QuotePrintService.Selection;
import com.novelrealm.module.passage.quotecard.print.QuotePrintService.Submission;
import com.novelrealm.module.passage.quotecard.recipe.CardRecipeRequest;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.storage.ImageEncodingService;
import com.novelrealm.platform.storage.ImageUploadValidator;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

@RestController
class QuotePrintController {

    private static final int MAXIMUM_MEGABYTES = 8;

    private final QuotePrintService prints;
    private final FileStorageService files;

    QuotePrintController(QuotePrintService prints, FileStorageService files) {
        this.prints = prints;
        this.files = files;
    }

    @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, schema = @Schema(type = "string"))
    @RequestBody(required = true, content = @Content(mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
            schema = @Schema(implementation = PrintUpload.class)))
    @PostMapping(value = "/api/quotes/{quoteId}/card/prints", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    QuotePrintResponse create(@PathVariable long quoteId,
            @Parameter(hidden = true) @RequestPart("recipe") @Valid CardRecipeRequest recipe,
            MultipartHttpServletRequest request, Authentication auth)
            throws ServletException, IOException {
        var part = request.getPart("recipe");
        var file = request.getFile("recipe");
        var image = request.getFile("image");

        if (image == null) {
            throw new ApiException(ErrorKind.Platform.UPLOAD_MISSING);
        }

        if (part != null) {
            QuotePrintValidator.size(part.getSize());
        } else if (file != null) {
            QuotePrintValidator.size(file.getSize());
        }

        boolean current = switch (request.getParameter("current")) {
            case "true" -> true;
            case "false" -> false;
            case null, default -> throw new ApiException(ErrorKind.Platform.INVALID_PARAMETER, Map.of("name", "current"));
        };

        var selection = new Selection(current, request.getHeader("Idempotency-Key"));

        return prints.create(auth.getName(), quoteId, read(recipe, image, request.getFile("photo")), selection);
    }

    private Submission read(CardRecipeRequest recipe, MultipartFile image, @Nullable MultipartFile photo) {
        byte[] received = ImageUploadValidator.readJpeg(image, MAXIMUM_MEGABYTES);

        return new Submission(recipe, received, ImageEncodingService.encode(received, QuotePrintValidator::dimensions),
                photo == null ? null : files.readEncodedImage(photo, MAXIMUM_MEGABYTES));
    }

    record PrintUpload(CardRecipeRequest recipe, @Schema(type = "string", format = "binary") MultipartFile image,
            @Nullable @Schema(type = "string", format = "binary") MultipartFile photo, boolean current) {}
}
