.method public final modRefreshExif(Landroid/net/Uri;)V
    .registers 9

    invoke-virtual {p0}, Lcom/oplus/gallery/photo_page/ui/PhotoFragment;->o3()Lcom/oplus/gallery/photo_page/viewmodel/PhotoViewModel;
    move-result-object v0
    invoke-virtual {v0}, Lcom/oplus/gallery/photo_page/viewmodel/PhotoViewModel;->F()Lcom/oplus/gallery/photo_page/viewmodel/dataloading/c;
    move-result-object v1
    iget-object v1, v1, Lcom/oplus/gallery/photo_page/viewmodel/dataloading/c;->f:Lkotlinx/coroutines/flow/MutableStateFlow;
    invoke-interface {v1}, Lkotlinx/coroutines/flow/StateFlow;->getValue()Ljava/lang/Object;
    move-result-object v1
    check-cast v1, Lcom/oplus/aiunit/vision/nmb;
    if-eqz v1, :done
    iget-object v1, v1, Lcom/oplus/aiunit/vision/nmb;->b:Lcom/oplus/gallery/photo_page/viewmodel/dataloading/PhotoItemViewData;
    if-eqz v1, :done
    iget-object v2, v1, Lcom/oplus/gallery/photo_page/viewmodel/dataloading/PhotoItemViewData;->a:Lcom/oplus/aiunit/vision/kao;
    invoke-virtual {v2}, Lcom/oplus/gallery/business_lib/model/data/base/MediaObject;->e()Landroid/net/Uri;
    move-result-object v2
    invoke-virtual {p1, v2}, Landroid/net/Uri;->equals(Ljava/lang/Object;)Z
    move-result v2
    if-eqz v2, :done

    invoke-virtual {v0}, Lcom/oplus/gallery/photo_page/viewmodel/PhotoViewModel;->G()Lcom/oplus/aiunit/vision/f5v;
    move-result-object v0
    iget-object v2, v0, Lcom/oplus/aiunit/vision/f5v;->k:[Lcom/oplus/gallery/photo_page/viewmodel/details/d;
    const/4 v3, 0x0
    array-length v4, v2
    :invalidate
    if-ge v3, v4, :reload
    aget-object v5, v2, v3
    if-eqz v5, :next
    iget-object v6, v5, Lcom/oplus/gallery/photo_page/viewmodel/details/d;->c:Lcom/oplus/aiunit/vision/kao;
    invoke-virtual {v6}, Lcom/oplus/gallery/business_lib/model/data/base/MediaObject;->e()Landroid/net/Uri;
    move-result-object v6
    invoke-virtual {p1, v6}, Landroid/net/Uri;->equals(Ljava/lang/Object;)Z
    move-result v6
    if-eqz v6, :next
    invoke-virtual {v5}, Lcom/oplus/gallery/photo_page/viewmodel/details/d;->b()V
    const/4 v5, 0x0
    aput-object v5, v2, v3
    :next
    add-int/lit8 v3, v3, 0x1
    goto :invalidate

    :reload
    new-instance v2, Lcom/oplus/aiunit/vision/nmb;
    invoke-direct {v2, v1, v1}, Lcom/oplus/aiunit/vision/nmb;-><init>(Lcom/oplus/gallery/photo_page/viewmodel/dataloading/PhotoItemViewData;Lcom/oplus/gallery/photo_page/viewmodel/dataloading/PhotoItemViewData;)V
    const/4 v1, 0x1
    invoke-virtual {v0, v1, v2}, Lcom/oplus/aiunit/vision/f5v;->g(ZLcom/oplus/aiunit/vision/nmb;)V
    :done
    return-void
.end method
