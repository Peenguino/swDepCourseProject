package it.course.imaging.image;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// JML: nullable_by_default because description is optional (ImageService.update maps null to ""); a nullable
// modifier on the component itself is ignored by OpenJML 21.0.29 when the component also has a Java annotation.
// title stays required: ImageService.update states request.title() != null in its precondition (@NotBlank here).
public /*@ nullable_by_default @*/ record UpdateImageRequest(
        @NotBlank @Size(max = 120) String title,
        @Size(max = 1000) String description) {
}
