.method private modFocusedItem()Lcom/oplus/aiunit/vision/kao;
    .registers 2

    iget-object v0, p0, Lcom/oplus/aiunit/vision/emx;->a:Lcom/oplus/aiunit/vision/ntk;
    invoke-interface {v0}, Lcom/oplus/aiunit/vision/ntk;->n0()Ljava/lang/Object;
    move-result-object v0
    check-cast v0, Lcom/oplus/gallery/photo_page/viewmodel/PhotoViewModel;
    invoke-virtual {v0}, Lcom/oplus/gallery/photo_page/viewmodel/PhotoViewModel;->F()Lcom/oplus/gallery/photo_page/viewmodel/dataloading/c;
    move-result-object v0
    iget-object v0, v0, Lcom/oplus/gallery/photo_page/viewmodel/dataloading/c;->f:Lkotlinx/coroutines/flow/MutableStateFlow;
    invoke-interface {v0}, Lkotlinx/coroutines/flow/StateFlow;->getValue()Ljava/lang/Object;
    move-result-object v0
    check-cast v0, Lcom/oplus/aiunit/vision/nmb;
    if-eqz v0, :missing
    iget-object v0, v0, Lcom/oplus/aiunit/vision/nmb;->b:Lcom/oplus/gallery/photo_page/viewmodel/dataloading/PhotoItemViewData;
    if-eqz v0, :missing
    iget-object v0, v0, Lcom/oplus/gallery/photo_page/viewmodel/dataloading/PhotoItemViewData;->a:Lcom/oplus/aiunit/vision/kao;
    return-object v0
    :missing
    const/4 v0, 0x0
    return-object v0
.end method

.method private modFragment()Landroidx/fragment/app/Fragment;
    .registers 2

    iget-object v0, p0, Lcom/oplus/aiunit/vision/emx;->a:Lcom/oplus/aiunit/vision/ntk;
    invoke-interface {v0}, Lcom/oplus/aiunit/vision/ntk;->e1()Ljava/lang/Object;
    move-result-object v0
    check-cast v0, Landroidx/fragment/app/Fragment;
    return-object v0
.end method

.method private modAppendOverflow(Ljava/util/ArrayList;Ljava/util/ArrayList;)V
    .registers 8

    invoke-direct {p0}, Lcom/oplus/aiunit/vision/emx;->modFocusedItem()Lcom/oplus/aiunit/vision/kao;
    move-result-object v0
    if-eqz v0, :done
    invoke-virtual {v0}, Lcom/oplus/gallery/business_lib/model/data/base/MediaObject;->e()Landroid/net/Uri;
    move-result-object v1
    invoke-virtual {v0}, Lcom/oplus/aiunit/vision/kao;->H()Ljava/lang/String;
    move-result-object v2
    invoke-direct {p0}, Lcom/oplus/aiunit/vision/emx;->modFragment()Landroidx/fragment/app/Fragment;
    move-result-object v0
    invoke-static {v0, v1, v2}, Lcom/oplus/gallery/mod/PhotoTools;->isPhoto(Landroidx/fragment/app/Fragment;Landroid/net/Uri;Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :done
    iget-object v0, p0, Lcom/oplus/aiunit/vision/emx;->h:Lcom/coui/appcompat/toolbar/COUIToolbar;
    if-eqz v0, :done
    invoke-virtual {v0}, Lcom/coui/appcompat/toolbar/COUIToolbar;->getMenu()Landroid/view/Menu;
    move-result-object v0
    invoke-static {v0}, Lcom/oplus/gallery/mod/PhotoTools;->register(Landroid/view/Menu;)V
    const v1, 0x6f164021
    invoke-static {v0, v1, p1, p2}, Lcom/oplus/aiunit/vision/emx;->modAppendItem(Landroid/view/Menu;ILjava/util/ArrayList;Ljava/util/ArrayList;)V
    const v1, 0x6f164022
    invoke-static {v0, v1, p1, p2}, Lcom/oplus/aiunit/vision/emx;->modAppendItem(Landroid/view/Menu;ILjava/util/ArrayList;Ljava/util/ArrayList;)V
    :done
    return-void
.end method

.method private static modAppendItem(Landroid/view/Menu;ILjava/util/ArrayList;Ljava/util/ArrayList;)V
    .registers 11

    invoke-interface {p0, p1}, Landroid/view/Menu;->findItem(I)Landroid/view/MenuItem;
    move-result-object v0
    if-eqz v0, :done
    invoke-interface {v0}, Landroid/view/MenuItem;->getTitle()Ljava/lang/CharSequence;
    move-result-object p0
    invoke-interface {p0}, Ljava/lang/CharSequence;->toString()Ljava/lang/String;
    move-result-object p0

    new-instance v0, Lcom/oplus/aiunit/vision/rex$c;
    move v1, p1
    const/4 v2, 0x0
    const/4 v3, 0x0
    const/4 v4, 0x0
    const-wide/16 v5, 0x0
    invoke-direct/range {v0 .. v6}, Lcom/oplus/aiunit/vision/rex$c;-><init>(IIIIJ)V
    invoke-virtual {p2, v0}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z

    new-instance v0, Lcom/oplus/aiunit/vision/rex$a;
    const/4 v1, 0x0
    invoke-direct {v0, p0, v1}, Lcom/oplus/aiunit/vision/rex$a;-><init>(Ljava/lang/String;I)V
    invoke-virtual {p3, v0}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z
    :done
    return-void
.end method

.method public final modSelect(I)Z
    .registers 6

    const v0, 0x6f164021
    if-eq p1, v0, :ours
    const v0, 0x6f164022
    if-eq p1, v0, :ours
    const/4 v0, 0x0
    return v0

    :ours
    iget-object v0, p0, Lcom/oplus/aiunit/vision/emx;->h:Lcom/coui/appcompat/toolbar/COUIToolbar;
    invoke-virtual {v0}, Lcom/coui/appcompat/toolbar/COUIToolbar;->getMenu()Landroid/view/Menu;
    move-result-object v0
    invoke-direct {p0}, Lcom/oplus/aiunit/vision/emx;->modFragment()Landroidx/fragment/app/Fragment;
    move-result-object v1
    invoke-direct {p0}, Lcom/oplus/aiunit/vision/emx;->modFocusedItem()Lcom/oplus/aiunit/vision/kao;
    move-result-object v2
    const/4 v3, 0x0
    if-eqz v2, :dispatch
    invoke-virtual {v2}, Lcom/oplus/gallery/business_lib/model/data/base/MediaObject;->e()Landroid/net/Uri;
    move-result-object v3
    :dispatch
    invoke-static {v1, v0, v3, p1}, Lcom/oplus/gallery/mod/PhotoTools;->select(Landroidx/fragment/app/Fragment;Landroid/view/Menu;Landroid/net/Uri;I)Z
    move-result v0
    return v0
.end method
